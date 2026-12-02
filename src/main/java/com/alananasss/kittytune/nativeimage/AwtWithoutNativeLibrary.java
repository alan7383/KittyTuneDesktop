package com.alananasss.kittytune.nativeimage;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;

/*
 * AWT's event classes without AWT's native library, in the native image only.
 *
 * Compose desktop carries input as AWT objects: every key press reaches it as a java.awt.event.KeyEvent built by
 * Nucleus around a plain java.awt.Component, and drag and drop as java.awt.dnd events. Those are ordinary Java
 * objects, but each class's static initialiser loads libawt and calls a native initIDs(), which only caches JNI
 * field IDs for AWT's own native peers. Nucleus draws with Tao and never creates a peer or a toolkit, so nothing
 * ever reads those IDs: loading the library and caching them is replaced by nothing, and the library is not shipped.
 * (MouseEvent's initialiser also starts the toolkit itself; wheel scrolls therefore avoid it altogether, see
 * Target_dev_nucleusframework_window_tao_event_TaoSyntheticMouseWheelEventKt.)
 */

@TargetClass(className = "java.awt.Toolkit")
final class Target_java_awt_Toolkit {
    @Substitute
    static void loadLibraries() {
    }

    @Substitute
    private static void initIDs() {
    }
}

@TargetClass(className = "java.awt.event.NativeLibLoader")
final class Target_java_awt_event_NativeLibLoader {
    @Substitute
    static void loadLibraries() {
    }
}

@TargetClass(className = "java.awt.AWTEvent")
final class Target_java_awt_AWTEvent {
    @Substitute
    private static void initIDs() {
    }
}

@TargetClass(className = "java.awt.event.InputEvent")
final class Target_java_awt_event_InputEvent {
    @Substitute
    private static void initIDs() {
    }
}

@TargetClass(className = "java.awt.event.KeyEvent")
final class Target_java_awt_event_KeyEvent {
    @Substitute
    private static void initIDs() {
    }
}

@TargetClass(className = "java.awt.event.MouseEvent")
final class Target_java_awt_event_MouseEvent {
    @Substitute
    private static void initIDs() {
    }
}

@TargetClass(className = "java.awt.Component")
final class Target_java_awt_Component {
    @Substitute
    private static void initIDs() {
    }
}

@TargetClass(className = "java.awt.Container")
final class Target_java_awt_Container {
    @Substitute
    private static void initIDs() {
    }
}

@TargetClass(className = "java.awt.Cursor")
final class Target_java_awt_Cursor {
    @Substitute
    private static void initIDs() {
    }
}

@TargetClass(className = "java.awt.Insets")
final class Target_java_awt_Insets {
    @Substitute
    private static void initIDs() {
    }
}

@TargetClass(className = "java.awt.Dimension")
final class Target_java_awt_Dimension {
    @Substitute
    private static void initIDs() {
    }
}
