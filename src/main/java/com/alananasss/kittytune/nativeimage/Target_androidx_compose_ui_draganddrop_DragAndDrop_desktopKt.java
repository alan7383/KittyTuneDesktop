package com.alananasss.kittytune.nativeimage;

import androidx.compose.ui.draganddrop.DragAndDropEvent;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import dev.nucleusframework.window.tao.TaoDragAndDropPayload;
import dev.nucleusframework.window.tao.dnd.TaoDropTransferable;
import java.awt.datatransfer.Transferable;

/** What Compose reads of a drop, from AwtFreeInput's event. java.awt.datatransfer is plain Java, apart from AWT. */
@TargetClass(className = "androidx.compose.ui.draganddrop.DragAndDrop_desktopKt")
final class Target_androidx_compose_ui_draganddrop_DragAndDrop_desktopKt {

    @Substitute
    public static Transferable getAwtTransferable(DragAndDropEvent event) {
        Object payload = event.getNativeEvent();
        if (payload instanceof TaoDragAndDropPayload) {
            return new TaoDropTransferable((TaoDragAndDropPayload) payload);
        }
        throw new IllegalStateException("Unrecognized drag event: " + payload);
    }
}
