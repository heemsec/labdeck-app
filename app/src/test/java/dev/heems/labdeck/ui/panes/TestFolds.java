package dev.heems.labdeck.ui.panes;

import android.graphics.Rect;
import androidx.window.layout.FoldingFeature;
import androidx.window.layout.WindowLayoutInfo;
import androidx.window.testing.layout.DisplayFeatureTesting;
import androidx.window.testing.layout.WindowLayoutInfoTesting;

/** Kotlin cannot see this file-facade class, so the UI test builds features here. */
public final class TestFolds {
    private TestFolds() {}

    public static FoldingFeature vertical(Rect bounds, int center, int size) {
        return DisplayFeatureTesting.createFoldingFeature(
            bounds,
            center,
            size,
            FoldingFeature.State.HALF_OPENED,
            FoldingFeature.Orientation.VERTICAL
        );
    }

    public static FoldingFeature horizontal(Rect bounds, int center, int size) {
        return DisplayFeatureTesting.createFoldingFeature(
            bounds,
            center,
            size,
            FoldingFeature.State.HALF_OPENED,
            FoldingFeature.Orientation.HORIZONTAL
        );
    }

    public static WindowLayoutInfo layout(FoldingFeature feature) {
        return WindowLayoutInfoTesting.createWindowLayoutInfo(java.util.List.of(feature));
    }

    public static WindowLayoutInfo empty() {
        return WindowLayoutInfoTesting.createWindowLayoutInfo(java.util.List.of());
    }
}
