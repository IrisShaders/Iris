package net.irisshaders.iris.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.irisshaders.iris.layer.RenderingWrapper;
import net.irisshaders.iris.layer.WrappedPreparedRenderType;
import net.irisshaders.iris.vertices.ImmediateState;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Objects;

@Mixin(PreparedRenderType.class)
public class MixinPreparedRenderType implements WrappedPreparedRenderType {
	@Shadow
	@Final
	private String name;

	@Unique
	private RenderingWrapper wrapper;

	// fixes a stupid bug where if you have a block display of a banner and a real banner, the real banner gets a mismatched program
	@ModifyReturnValue(method = "equals", at = @At("RETURN"))
	private boolean iris$compareWrappers(boolean original, Object other) {
		return original && Objects.equals(this.wrapper, ((MixinPreparedRenderType) other).wrapper);
	}

	@WrapMethod(method = "draw")
	private void iris$wrapBuffer(StagedVertexBuffer.ExecuteInfo info, RenderPass renderPass, RenderPipeline renderPipeline,
		Operation<Void> original) {
		if (wrapper != null)
			wrapper.setup();
		boolean previous = ImmediateState.entityCutoutZOffset.get();
		ImmediateState.entityCutoutZOffset.set("entity_cutout_z_offset".equals(this.name));
		try {
			original.call(info, renderPass, renderPipeline);
		} finally {
			ImmediateState.entityCutoutZOffset.set(previous);
			if (wrapper != null)
				wrapper.clear();
		}
	}

	@Override
	public void setRenderWrapper(RenderingWrapper wrapper) {
		this.wrapper = wrapper;
	}
}
