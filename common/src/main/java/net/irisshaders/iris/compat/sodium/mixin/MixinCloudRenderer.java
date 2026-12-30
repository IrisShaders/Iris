package net.irisshaders.iris.compat.sodium.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.caffeinemc.mods.sodium.api.util.ColorABGR;
import net.caffeinemc.mods.sodium.api.vertex.attributes.common.ColorAttribute;
import net.caffeinemc.mods.sodium.api.vertex.attributes.common.PositionAttribute;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import net.caffeinemc.mods.sodium.api.vertex.format.common.ColorVertex;
import net.caffeinemc.mods.sodium.client.render.immediate.CloudRenderer;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.ShaderRenderingPipeline;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.vertices.IrisVertexFormats;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.GeometryUtils;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(CloudRenderer.class)
public abstract class MixinCloudRenderer {
	@ModifyArg(
		method = "rebuildGeometry",
		at = @At(
			value = "INVOKE",
			target = "Lcom/mojang/blaze3d/vertex/Tesselator;begin(Lcom/mojang/blaze3d/vertex/VertexFormat$Mode;Lcom/mojang/blaze3d/vertex/VertexFormat;)Lcom/mojang/blaze3d/vertex/BufferBuilder;"
		),
		index = 1
	)
	private static VertexFormat iris$cloudBufferFormat(VertexFormat format) {
		return IrisVertexFormats.CLOUDS;
	}

	@WrapOperation(
		method = {"emitCellGeometryFlat", "emitCellGeometryExterior", "emitCellGeometryInterior"},
		at = {
			@At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/api/vertex/buffer/VertexBufferWriter;push(Lorg/lwjgl/system/MemoryStack;JILcom/mojang/blaze3d/vertex/VertexFormat;)V"),
			@At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/api/vertex/buffer/VertexBufferWriter;sodium$push(Lorg/lwjgl/system/MemoryStack;JILcom/mojang/blaze3d/vertex/VertexFormat;)V")
		}
	)
	private static void iris$addCloudNormals(
		VertexBufferWriter writer,
		MemoryStack stack,
		long vertices,
		int count,
		VertexFormat format,
		Operation<Void> original
	) {
		VertexConsumer buffer = (VertexConsumer) writer;
		Vector3f pos = new Vector3f();
		Vector3f v1 = new Vector3f();
		Vector3f v2 = new Vector3f();
		Vector3f normal = new Vector3f();
		for (int i = 0; i < count; i++) {
			long vertex = vertices + (long) i * ColorVertex.STRIDE;
			iris$readPosition(vertex, pos);
			if (i % 4 == 0) {
				iris$readPosition(vertex + ColorVertex.STRIDE, v1);
				iris$readPosition(vertex + 2L * ColorVertex.STRIDE, v2);
				GeometryUtils.normal(pos, v1, v2, normal);
			}
			int color = ColorAttribute.get(vertex + 12);
			buffer.addVertex(pos.x, pos.y, pos.z)
				.setColor(
					ColorABGR.unpackRed(color),
					ColorABGR.unpackGreen(color),
					ColorABGR.unpackBlue(color),
					ColorABGR.unpackAlpha(color)
				)
				.setNormal(normal.x, normal.y, normal.z);
		}
	}

	@Unique
	private static void iris$readPosition(long vertex, Vector3f dest) {
		dest.set(PositionAttribute.getX(vertex), PositionAttribute.getY(vertex), PositionAttribute.getZ(vertex));
	}

	@ModifyArg(
		method = "render",
		at = @At(
			value = "INVOKE",
			target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;drawWithShader(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/renderer/ShaderInstance;)V"
		),
		index = 2
	)
	private ShaderInstance iris$useCloudShader(ShaderInstance shader) {
		if (Iris.getPipelineManager().getPipelineNullable() instanceof ShaderRenderingPipeline pipeline) {
			return pipeline.getShaderMap().getShader(ShaderKey.CLOUDS_SODIUM);
		}
		return shader;
	}
}
