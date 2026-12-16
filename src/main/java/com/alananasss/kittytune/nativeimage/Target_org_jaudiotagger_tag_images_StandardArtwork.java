package com.alananasss.kittytune.nativeimage;

import com.alananasss.kittytune.core.image.SkiaImages;
import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import java.io.IOException;
import org.jetbrains.skia.Image;

/** Decodes artwork dimensions via Skia instead of javax.imageio/BufferedImage in jaudiotagger. */
@TargetClass(className = "org.jaudiotagger.tag.images.StandardArtwork")
final class Target_org_jaudiotagger_tag_images_StandardArtwork {

    @Alias
    public native byte[] getBinaryData();

    @Alias
    public native void setWidth(int width);

    @Alias
    public native void setHeight(int height);

    @Substitute
    public boolean setImageFromData() {
        byte[] bytes = getBinaryData();
        if (bytes == null || bytes.length == 0) {
            return false;
        }
        Image decoded = SkiaImages.INSTANCE.decode(bytes);
        if (decoded == null) {
            return false;
        }
        try {
            setWidth(decoded.getWidth());
            setHeight(decoded.getHeight());
            return true;
        } finally {
            decoded.close();
        }
    }

    @Substitute
    public Object getImage() throws IOException {
        throw new IOException("ImageIO artwork decoding is disabled in native builds");
    }
}
