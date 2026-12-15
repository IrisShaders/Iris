package net.irisshaders.iris.samplers;

import com.google.common.collect.ImmutableSet;
import net.irisshaders.iris.gl.image.ImageHolder;
import net.irisshaders.iris.shaderpack.properties.PackShadowDirectives;
import net.irisshaders.iris.shadows.ShadowRenderTargets;
import net.irisshaders.iris.targets.CustomImage;
import net.irisshaders.iris.targets.RenderTarget;
import net.irisshaders.iris.targets.RenderTargets;

import java.util.Set;
import java.util.function.Supplier;

public class IrisImages {
	public static void addRenderTargetImages(ImageHolder images, Supplier<ImmutableSet<Integer>> flipped, RenderTargets renderTargets) {
		for (int i = 0; i < renderTargets.getRenderTargetCount(); i++) {
			final int index = i;

			final String name = "colorimg" + i;

			if (!images.hasImage(name)) {
				continue;
			}

			renderTargets.createIfUnsure(index);
			RenderTarget target = renderTargets.getOrCreate(index);
			target.enableStorage();

			// Note: image bindings *are* impacted by buffer flips.
			images.addRenderTargetImage(target, () -> flipped.get().contains(index), name);
		}
	}

	public static boolean hasShadowImages(ImageHolder images) {
		if (images == null) {
			return false;
		}
		for (int i = 0; i < PackShadowDirectives.MAX_SHADOW_COLOR_BUFFERS_IRIS; i++) {
			if (images.hasImage("shadowcolorimg" + i)) {
				return true;
			}
		}
		return false;
	}

	public static boolean hasRenderTargetImages(ImageHolder images, RenderTargets targets) {
		for (int i = 0; i < targets.getRenderTargetCount(); i++) {
			if (images != null && images.hasImage("colorimg" + i)) {
				return true;
			}
		}
		return false;
	}

	public static void addShadowColorImages(ImageHolder images, ShadowRenderTargets shadowRenderTargets, ImmutableSet<Integer> flipped) {
		if (images == null) {
			return;
		}
		for (int i = 0; i < shadowRenderTargets.getNumColorTextures(); i++) {
			final int index = i;

			if (!images.hasImage("shadowcolorimg" + i)) {
				continue;
			}

			RenderTarget target = shadowRenderTargets.getOrCreate(index);
			target.enableStorage();
			images.addRenderTargetImage(target, () -> flipped == null ? shadowRenderTargets.isFlipped(index) : flipped.contains(index),
				"shadowcolorimg" + i);
		}
	}

	public static void addCustomImages(ImageHolder images, Set<CustomImage> customImages) {
		customImages.forEach(image -> images.addImage(image::image, image.getInternalFormat(), image.getName()));
	}
}
