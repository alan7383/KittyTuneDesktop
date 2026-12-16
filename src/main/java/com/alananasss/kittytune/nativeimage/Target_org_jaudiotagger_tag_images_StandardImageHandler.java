package com.alananasss.kittytune.nativeimage;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.jaudiotagger.tag.images.Artwork;

/** Stubs AWT/ImageIO artwork resizing helpers in jaudiotagger (unused by KittyTune). */
@TargetClass(className = "org.jaudiotagger.tag.images.StandardImageHandler")
final class Target_org_jaudiotagger_tag_images_StandardImageHandler {

    @Substitute
    public void reduceQuality(Artwork artwork, int maxSize) throws IOException {
    }

    @Substitute
    public void makeSmaller(Artwork artwork, int size) throws IOException {
    }

    @Substitute
    public boolean isMimeTypeWritable(String mimeType) {
        return false;
    }

    @Substitute
    public byte[] writeImage(BufferedImage bi, String mimeType) throws IOException {
        throw new IOException("ImageIO artwork encoding is disabled in native builds");
    }

    @Substitute
    public byte[] writeImageAsPng(BufferedImage bi) throws IOException {
        throw new IOException("ImageIO artwork encoding is disabled in native builds");
    }

    @Substitute
    public void showReadFormats() {
    }

    @Substitute
    public void showWriteFormats() {
    }
}
