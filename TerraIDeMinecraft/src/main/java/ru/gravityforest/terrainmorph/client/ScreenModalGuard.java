package ru.gravityforest.terrainmorph.client;

import java.util.Set;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.widget.ClickableWidget;

public final class ScreenModalGuard {
    private ScreenModalGuard() { }

    public static void lock(Iterable<? extends Element> elements, boolean maskOnTop,
                            boolean otherPopupOnTop, boolean gradientEditorOpen,
                            ClickableWidget maskSearch, ClickableWidget presetName,
                            Set<? extends ClickableWidget> gradientButtons) {
        for (Element element : elements) {
            if (!(element instanceof ClickableWidget widget)) continue;
            boolean isMaskSearch = maskOnTop && widget == maskSearch;
            boolean isGradientControl = !maskOnTop && !otherPopupOnTop && gradientEditorOpen
                    && (gradientButtons.contains(widget) || widget == presetName);
            if (isMaskSearch || isGradientControl) continue;
            widget.active = false;
            widget.visible = false;
            widget.setFocused(false);
        }
    }
}
