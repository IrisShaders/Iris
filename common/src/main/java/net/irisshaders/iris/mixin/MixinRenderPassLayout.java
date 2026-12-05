package net.irisshaders.iris.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import net.irisshaders.iris.backend.FramebufferDescription;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(RenderPassLayout.Builder.Subpass.class)
public class MixinRenderPassLayout {
	@Shadow
	@Final
	private String name;

	@ModifyConstant(method = "withColorAttachment(Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout$Builder$Attachment;I)Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout$Builder$Subpass;", constant = @Constant(intValue = RenderPassLayout.MAX_COLOR_ATTACHMENTS))
	private int iris$allowPackColorAttachments(int limit) {
		return "Iris".equals(this.name) ? FramebufferDescription.MAX_COLOR_ATTACHMENTS - 1 : limit;
	}
}
