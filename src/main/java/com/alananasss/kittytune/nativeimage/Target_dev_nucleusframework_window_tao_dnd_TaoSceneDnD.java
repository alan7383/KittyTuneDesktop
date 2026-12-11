package com.alananasss.kittytune.nativeimage;

import androidx.compose.ui.draganddrop.DragAndDropEvent;
import com.alananasss.kittytune.core.AwtFreeInput;
import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import dev.nucleusframework.window.tao.TaoDragAndDropPayload;

/** Drags and drops without java.awt.dnd events, in the native image only: see AwtFreeInput. */
@TargetClass(className = "dev.nucleusframework.window.tao.dnd.TaoSceneDnD")
final class Target_dev_nucleusframework_window_tao_dnd_TaoSceneDnD {

    @Alias
    private static TaoDragAndDropPayload EMPTY_PAYLOAD;

    @Substitute
    private DragAndDropEvent makeEvent(int xPx, int yPx, TaoDragAndDropPayload data, boolean drop) {
        return AwtFreeInput.drag(xPx, yPx, data != null ? data : EMPTY_PAYLOAD);
    }
}
