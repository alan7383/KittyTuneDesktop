package com.alananasss.kittytune.nativeimage;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import java.awt.image.BufferedImage;
import java.io.IOException;

/** Prevents jaudiotagger ASF tag fields from pulling javax.imageio into native images. */
@TargetClass(className = "org.jaudiotagger.tag.asf.AbstractAsfTagImageField")
final class Target_org_jaudiotagger_tag_asf_AbstractAsfTagImageField {

    @Substitute
    public BufferedImage getImage() throws IOException {
        throw new IOException("ImageIO artwork decoding is disabled in native builds");
    }
}
