package se.petly.petlyid.pet;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;

/** Test pictures shared by PhotoProcessorTest and PetPhotoTest. */
public final class PhotoProcessorTestSupport {

    private PhotoProcessorTestSupport() {
    }

    /**
     * A tiny PNG whose header claims it is width x height. The file is a few hundred bytes,
     * but decoding it in full would need width x height x 4 bytes of memory.
     */
    public static byte[] pngClaimingSize(int width, int height) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", out);
        byte[] png = out.toByteArray();
        // 8-byte signature, then the IHDR chunk: length (4), "IHDR" (4), width (4), height (4), ..., CRC
        ByteBuffer.wrap(png, 16, 8).putInt(width).putInt(height);
        CRC32 crc = new CRC32();
        crc.update(png, 12, 4 + 13);
        ByteBuffer.wrap(png, 29, 4).putInt((int) crc.getValue());
        return png;
    }
}
