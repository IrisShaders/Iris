package net.irisshaders.batchedentityrendering.mixin;

import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderType.CompositeState.class)
public interface CompositeStateAccessor {
	@Accessor("shaderState")
	RenderStateShard.ShaderStateShard getShader();

	@Accessor("transparencyState")
	RenderStateShard.TransparencyStateShard getTransparency();

	@Accessor("depthTestState")
    RenderStateShard.DepthTestStateShard getDepth();
}
