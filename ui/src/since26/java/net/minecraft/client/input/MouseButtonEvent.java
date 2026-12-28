package net.minecraft.client.input;

public final class MouseButtonEvent {
    public MouseButtonEvent(double x, double y, MouseButtonInfo button) {}

    public native double x();

    public native double y();

    public native int button();
}
