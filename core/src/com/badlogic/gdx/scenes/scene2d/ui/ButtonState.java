package com.badlogic.gdx.scenes.scene2d.ui;

/** Updates Button's package-private checked flag without firing events or changing its group. */
public final class ButtonState {
    private ButtonState() {}

    public static void setChecked(Button button, boolean checked) {
        button.isChecked = checked;
    }
}
