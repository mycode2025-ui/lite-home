package com.local.litehome;

final class PopupLayout {
    private PopupLayout() {}

    static Box place(float screenWidth, float screenHeight,
                     float anchorLeft, float anchorTop, float anchorRight, float anchorBottom,
                     float menuWidth, float menuHeight, float edgeMargin, float anchorGap) {
        float center = (anchorLeft + anchorRight) / 2f;
        float left = Math.max(edgeMargin,
                Math.min(center - menuWidth / 2f, screenWidth - edgeMargin - menuWidth));
        boolean below = anchorBottom + anchorGap + menuHeight <= screenHeight - edgeMargin;
        float top = below ? anchorBottom + anchorGap : anchorTop - anchorGap - menuHeight;
        top = Math.max(edgeMargin, Math.min(top, screenHeight - edgeMargin - menuHeight));
        return new Box(left, top, left + menuWidth, top + menuHeight, below);
    }

    static final class Box {
        final float left;
        final float top;
        final float right;
        final float bottom;
        final boolean belowAnchor;

        Box(float left, float top, float right, float bottom, boolean belowAnchor) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.belowAnchor = belowAnchor;
        }
    }
}
