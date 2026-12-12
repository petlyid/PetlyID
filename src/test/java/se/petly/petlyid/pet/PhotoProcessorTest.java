package se.petly.petlyid.pet;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The EXIF orientation flag is applied the way phones and browsers do, and huge pictures can't use up the memory. */
class PhotoProcessorTest {

    private static final int RED = 0xFF0000;

    /** A 3x2 picture, white with a red top-left pixel. */
    private static BufferedImage marked() {
        BufferedImage image = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 2; y++) for (int x = 0; x < 3; x++) image.setRGB(x, y, 0xFFFFFF);
        image.setRGB(0, 0, RED);
        return image;
    }

    /** Where the red pixel ends up for each orientation, and the size after turning. */
    @Test
    void everyOrientationPutsTheTopLeftCornerInTheRightPlace() {
        int[][] expected = { // orientation -> x, y, width, height
                null,
                {0, 0, 3, 2}, // 1 upright
                {2, 0, 3, 2}, // 2 mirrored
                {2, 1, 3, 2}, // 3 upside down
                {0, 1, 3, 2}, // 4 mirrored upside down
                {0, 0, 2, 3}, // 5 mirrored + quarter turn
                {1, 0, 2, 3}, // 6 quarter turn right
                {1, 2, 2, 3}, // 7 mirrored + quarter turn left
                {0, 2, 2, 3}, // 8 quarter turn left
        };
        for (int o = 1; o <= 8; o++) {
            BufferedImage out = PhotoProcessor.applyOrientation(marked(), o);
            assertThat(out.getWidth()).as("width, orientation %d", o).isEqualTo(expected[o][2]);
            assertThat(out.getHeight()).as("height, orientation %d", o).isEqualTo(expected[o][3]);
            assertThat(out.getRGB(expected[o][0], expected[o][1]) & 0xFFFFFF)
                    .as("red corner, orientation %d", o).isEqualTo(RED);
        }
    }

    @Test
    void transparentPartsBecomeWhite() {
        BufferedImage clear = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
        assertThat(PhotoProcessor.applyOrientation(clear, 1).getRGB(0, 0) & 0xFFFFFF).isEqualTo(0xFFFFFF);
    }

    @Test
    void pictureWithTooManyPixelsIsRefusedBeforeItIsDecoded() throws IOException {
        byte[] bomb = PhotoProcessorTestSupport.pngClaimingSize(8000, 8000); // 64 MP: about 256 MB once decoded
        assertThat(bomb.length).isLessThan(1024);

        assertThatThrownBy(() -> new PhotoProcessor().toStoredJpeg(bomb))
                .isInstanceOf(InvalidPhotoException.class)
                .hasMessageContaining("photo.tooManyPixels");
    }

    @Test
    void justOverTheLimitIsRefused() throws IOException {
        byte[] png = PhotoProcessorTestSupport.pngClaimingSize(5001, 5000); // 25 005 000 pixels
        assertThatThrownBy(() -> new PhotoProcessor().toStoredJpeg(png))
                .isInstanceOf(InvalidPhotoException.class)
                .hasMessageContaining("photo.tooManyPixels");
    }

    @Test
    void bigPhotoIsDecodedAtReducedSizeAndStillStored() throws IOException {
        // A 24 MP photo, like the ones newer iPhones take
        BufferedImage big = new BufferedImage(5712, 4284, BufferedImage.TYPE_BYTE_GRAY);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(big, "jpeg", out);
        byte[] jpeg = out.toByteArray();

        BufferedImage decoded = PhotoProcessor.decode(jpeg);
        // read every 4th pixel: 1428 x 1071 instead of 5712 x 4284 (about 6 MB instead of 98 MB)
        assertThat(Math.max(decoded.getWidth(), decoded.getHeight())).isLessThanOrEqualTo(PhotoProcessor.MAX_DECODED_SIDE);
        assertThat(decoded.getWidth()).isEqualTo(1428);
        assertThat(decoded.getHeight()).isEqualTo(1071);

        byte[] stored = new PhotoProcessor().toStoredJpeg(jpeg);
        assertThat(stored.length).isLessThanOrEqualTo(PhotoProcessor.MAX_BYTES);
        BufferedImage shown = ImageIO.read(new ByteArrayInputStream(stored));
        assertThat(shown.getWidth()).isEqualTo(900);
        assertThat(shown.getHeight()).isEqualTo(675);
    }

    @Test
    void smallPhotoIsDecodedInFull() {
        assertThat(PhotoProcessor.subsampling(1800, 1200)).isEqualTo(1);
        assertThat(PhotoProcessor.subsampling(1801, 1200)).isEqualTo(2);
        assertThat(PhotoProcessor.subsampling(4000, 3000)).isEqualTo(3);
    }
}
