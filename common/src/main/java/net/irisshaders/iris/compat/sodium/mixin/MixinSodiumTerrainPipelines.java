package net.irisshaders.iris.compat.sodium.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ShaderCompilationParameters;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.SodiumTerrainPipelines;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.GraphicsBackend;
import net.irisshaders.iris.pipeline.IrisPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SodiumTerrainPipelines.class, remap = false)
public abstract class MixinSodiumTerrainPipelines {
	@Inject(method = "compileProgram", at = @At("RETURN"))
	private static void iris$preparePipelines(ShaderCompilationParameters parameters,
		CallbackInfoReturnable<RenderPipeline> cir) {
		if (parameters.stage() == null && GraphicsBackend.isVulkan() && Iris.isPackInUseQuick()) {
			IrisPipelines.registerPipeline(cir.getReturnValue());
		}
	}

	@Redirect(method = "createShader", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexType;getVertexFormat()Lcom/mojang/blaze3d/vertex/VertexFormat;"))
	private static VertexFormat iris$forceSoWeCanLookUpLater(ChunkVertexType vertexType) {
		return ChunkMeshFormats.COMPACT.getVertexFormat();
	}
}
