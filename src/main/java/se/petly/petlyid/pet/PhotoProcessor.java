package se.petly.petlyid.pet;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import org.springframework.stereotype.Component;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

/**
 * Turns an uploaded picture into the small JPEG that is stored and shown on the tag page:
 *   - turned upright (phones save photos sideways and set a "rotate me" flag instead),
 *   - shrunk until it is at most {@link #MAX_BYTES} (about 80 KB),
 *   - saved as a brand-new JPEG, so EXIF data from the camera (GPS location, phone model,
 *     time taken) is never kept. Only the pixels survive.
 */
@Component
public class PhotoProcessor {

    /** Target size of a stored photo. */
    public static final int MAX_BYTES = 80 * 1024;

    /** Longest side to start from. A tag page shows the photo at most about 300 px wide. */
    private static final int START_SIDE = 900;
    private static final int MIN_SIDE = 200;
    private static final float[] QUALITIES = {0.85f, 0.75f, 0.65f, 0.55f};

    /**
     * Refuse pictures this big before decoding them (a 1 MB file can claim to be 7000x7000).
     * 25 MP still lets through the 24 MP photos newer iPhones take by default.
     */
    static final long MAX_PIXELS = 25_000_000L;

    /**
     * Big pictures are decoded at reduced size: only every n-th pixel, so the decoded picture's
     * longest side is at most this. Twice START_SIDE leaves room for a sharp shrink, and keeps
     * memory to about 13 MB per copy (1800 x 1800 x 4 bytes) however big the upload is.
     */
    static final int MAX_DECODED_SIDE = 2 * START_SIDE;

    /** Keys of the texts in messages.properties, shown to the owner by OwnerController. */
    static final String NOT_A_PICTURE = "photo.notPicture";

    public byte[] toStoredJpeg(byte[] upload) {
        if (upload == null || upload.length == 0) {
            throw new InvalidPhotoException("photo.missing");
        }
        BufferedImage original = decode(upload);
        BufferedImage upright = applyOrientation(original, readOrientation(upload));

        int side = Math.min(START_SIDE, Math.max(upright.getWidth(), upright.getHeight()));
        while (true) {
            BufferedImage scaled = scaleToFit(upright, side);
            for (float quality : QUALITIES) {
                byte[] jpeg = writeJpeg(scaled, quality);
                if (jpeg.length <= MAX_BYTES) {
                    return jpeg;
                }
            }
            if (side <= MIN_SIDE) {
                // Practically unreachable (200 px at 55 % is a few KB), but never loop forever.
                return writeJpeg(scaled, QUALITIES[QUALITIES.length - 1]);
            }
            side = Math.max(MIN_SIDE, side * 3 / 4);
        }
    }

    /** Package-private for PhotoProcessorTest. */
    static BufferedImage decode(byte[] bytes) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (in == null) {
                throw new InvalidPhotoException(NOT_A_PICTURE);
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw new InvalidPhotoException(NOT_A_PICTURE);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true); // ignore metadata: we only want the pixels
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if ((long) width * height > MAX_PIXELS) {
                    throw new InvalidPhotoException("photo.tooManyPixels");
                }
                ImageReadParam param = reader.getDefaultReadParam();
                int step = subsampling(width, height);
                if (step > 1) {
                    param.setSourceSubsampling(step, step, 0, 0);
                }
                BufferedImage image = reader.read(0, param);
                if (image == null) {
                    throw new InvalidPhotoException(NOT_A_PICTURE);
                }
                return image;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof InvalidPhotoException invalid) throw invalid;
            throw new InvalidPhotoException(NOT_A_PICTURE);
        }
    }

    /** Read every n-th pixel in both directions, so the longest side ends up at most MAX_DECODED_SIDE. */
    static int subsampling(int width, int height) {
        int longest = Math.max(width, height);
        return Math.max(1, (longest + MAX_DECODED_SIDE - 1) / MAX_DECODED_SIDE);
    }

    /** EXIF orientation 1-8 (1 = already upright). Anything unreadable counts as upright. */
    static int readOrientation(byte[] bytes) {
        try {
            Metadata metadata = ImageMetadataReader.readMetadata(new ByteArrayInputStream(bytes));
            ExifIFD0Directory exif = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
            if (exif != null && exif.containsTag(ExifIFD0Directory.TAG_ORIENTATION)) {
                int orientation = exif.getInt(ExifIFD0Directory.TAG_ORIENTATION);
                return orientation >= 1 && orientation <= 8 ? orientation : 1;
            }
        } catch (Exception e) {
            // no or broken EXIF: show it as it is
        }
        return 1;
    }

    /** Rotates/flips the pixels the way the EXIF flag says, and flattens onto white (no transparency in JPEG). */
    static BufferedImage applyOrientation(BufferedImage src, int orientation) {
        int w = src.getWidth();
        int h = src.getHeight();
        boolean swap = orientation >= 5; // 5-8 turn the picture a quarter
        AffineTransform t = new AffineTransform();
        switch (orientation) {
            case 2 -> { t.translate(w, 0); t.scale(-1, 1); }                   // mirrored
            case 3 -> { t.translate(w, h); t.rotate(Math.PI); }                // upside down
            case 4 -> { t.translate(0, h); t.scale(1, -1); }                   // mirrored upside down
            case 5 -> { t.rotate(Math.PI / 2); t.scale(1, -1); }               // mirrored, quarter turn
            case 6 -> { t.translate(h, 0); t.rotate(Math.PI / 2); }            // quarter turn right
            case 7 -> { t.scale(-1, 1); t.translate(-h, 0); t.translate(0, w); t.rotate(-Math.PI / 2); }
            case 8 -> { t.translate(0, w); t.rotate(-Math.PI / 2); }           // quarter turn left
            default -> { }                                                      // 1: upright
        }
        BufferedImage out = new BufferedImage(swap ? h : w, swap ? w : h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, out.getWidth(), out.getHeight());
            g.drawImage(src, t, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    /** Shrinks (never enlarges) so the longest side is at most {@code side}, halving step by step for a sharp result. */
    private static BufferedImage scaleToFit(BufferedImage src, int side) {
        int longest = Math.max(src.getWidth(), src.getHeight());
        if (longest <= side) {
            return src;
        }
        int targetW = Math.max(1, Math.round((float) src.getWidth() * side / longest));
        int targetH = Math.max(1, Math.round((float) src.getHeight() * side / longest));
        BufferedImage current = src;
        int w = src.getWidth();
        int h = src.getHeight();
        do {
            w = Math.max(targetW, w / 2);
            h = Math.max(targetH, h / 2);
            BufferedImage next = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = next.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g.drawImage(current, 0, 0, w, h, null);
            } finally {
                g.dispose();
            }
            current = next;
        } while (w != targetW || h != targetH);
        return current;
    }

    /** A plain JPEG: no metadata is passed to the writer, so none is written. */
    private static byte[] writeJpeg(BufferedImage image, float quality) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(out);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
            writer.write(null, new IIOImage(image, null, null), param);
        } catch (IOException e) {
            throw new IllegalStateException("Could not save the photo as JPEG", e);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }
}
