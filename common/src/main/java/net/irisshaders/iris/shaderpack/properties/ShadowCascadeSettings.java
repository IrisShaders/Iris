package net.irisshaders.iris.shaderpack.properties;

import net.irisshaders.iris.Iris;

import java.util.Arrays;

/**
 * How a pack splits the sun's shadow map into cascades, from {@code shadow.cascades},
 * {@code shadow.cascadeSplit.<i>} and {@code shadow.cascadeCasterDistance} in shaders.properties.
 *
 * @param count          the cascades, 1 for a single map
 * @param splits         the view depth each cascade ends at, in blocks; NaN where the pack states none
 * @param casterDistance how far each cascade's box reaches toward the light past its bounding sphere, in blocks
 */
public record ShadowCascadeSettings(int count, float[] splits, float casterDistance) {
	public static final int MAX_CASCADES = 4;
	public static final ShadowCascadeSettings SINGLE = new ShadowCascadeSettings(1, new float[0], 0.0f);

	public boolean enabled() {
		return this.count > 1;
	}

	/**
	 * The view depth cascade {@code index} ends at. Where the pack states none it is the shadow distance times
	 * the square of {@code (index + 1) / count}, so the last cascade ends at the shadow distance.
	 */
	public float splitEnd(int index, float shadowDistance) {
		if (index < this.splits.length && !Float.isNaN(this.splits[index])) {
			return this.splits[index];
		}

		float share = (index + 1.0f) / this.count;
		return shadowDistance * share * share;
	}

	public static final class Builder {
		private int count = 1;
		private final float[] splits = new float[MAX_CASCADES];
		private float casterDistance = Float.NaN;

		public Builder() {
			Arrays.fill(this.splits, Float.NaN);
		}

		public void count(int count) {
			if (count < 1 || count > MAX_CASCADES) {
				Iris.logger.error("shadow.cascades must be between 1 and " + MAX_CASCADES + ", got " + count);
				return;
			}

			this.count = count;
		}

		public void split(int index, float end) {
			if (index < 0 || index >= MAX_CASCADES) {
				Iris.logger.error("shadow.cascadeSplit index must be between 0 and " + (MAX_CASCADES - 1) + ", got " + index);
				return;
			}

			this.splits[index] = end;
		}

		public void casterDistance(float distance) {
			this.casterDistance = distance;
		}

		public ShadowCascadeSettings build() {
			if (this.count == 1) {
				return SINGLE;
			}

			return new ShadowCascadeSettings(this.count, Arrays.copyOf(this.splits, this.count),
				Float.isNaN(this.casterDistance) ? 256.0f : this.casterDistance);
		}
	}
}
