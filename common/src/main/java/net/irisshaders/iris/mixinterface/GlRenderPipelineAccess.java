package net.irisshaders.iris.mixinterface;

import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;

public interface GlRenderPipelineAccess {
	CompiledRenderPipeline.CreateInfo getCreateInfo();
}
