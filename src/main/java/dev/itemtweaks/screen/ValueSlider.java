package dev.itemtweaks.screen;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

public final class ValueSlider extends AbstractSliderButton {
	private final DoubleFunction<Component> formatter;
	private final DoubleConsumer listener;

	public ValueSlider(int x, int y, int width, int height, double value, DoubleFunction<Component> formatter, DoubleConsumer listener) {
		super(x, y, width, height, Component.empty(), Mth.clamp(value, 0.0, 1.0));
		this.formatter = formatter;
		this.listener = listener;
		this.updateMessage();
	}

	public double ratio() {
		return this.value;
	}

	public void setRatio(double value) {
		this.value = Mth.clamp(value, 0.0, 1.0);
		this.updateMessage();
	}

	@Override
	protected void updateMessage() {
		if (this.formatter != null) {
			this.setMessage(this.formatter.apply(this.value));
		}
	}

	@Override
	protected void applyValue() {
		if (this.listener != null) {
			this.listener.accept(this.value);
		}
	}
}
