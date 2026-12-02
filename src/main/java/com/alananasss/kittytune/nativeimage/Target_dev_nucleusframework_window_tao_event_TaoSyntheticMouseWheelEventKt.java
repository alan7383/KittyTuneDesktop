package com.alananasss.kittytune.nativeimage;

import androidx.compose.ui.scene.ComposeScene;
import com.alananasss.kittytune.core.AwtFreeScroll;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.oracle.svm.core.annotate.TargetElement;
import dev.nucleusframework.window.tao.TaoPointerScrollEvent;

/**
 * Wheel scrolls without a synthetic java.awt.event.MouseWheelEvent, in the native image only: see AwtFreeScroll.
 * The Kotlin name carries an inline-class mangling suffix, which Java cannot declare, hence TargetElement.
 */
@TargetClass(className = "dev.nucleusframework.window.tao.event.TaoSyntheticMouseWheelEventKt")
final class Target_dev_nucleusframework_window_tao_event_TaoSyntheticMouseWheelEventKt {

    @Substitute
    @TargetElement(name = "dispatchAwtShapedScroll-x1yWK2U")
    public static void dispatchAwtShapedScroll(ComposeScene scene, float x, float y, TaoPointerScrollEvent event, int keyboardModifiers) {
        AwtFreeScroll.dispatch(scene, x, y, event.getDxAwt(), event.getDyAwt(), event.getScrollAmount(), keyboardModifiers);
    }
}
