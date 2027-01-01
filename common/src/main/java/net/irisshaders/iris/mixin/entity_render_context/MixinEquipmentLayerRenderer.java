package net.irisshaders.iris.mixin.entity_render_context;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.irisshaders.iris.helpers.EntityState;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;


@Mixin(EquipmentLayerRenderer.class)
public abstract class MixinEquipmentLayerRenderer {
	private static final String V = "Lnet/minecraft/client/renderer/entity/layers/EquipmentLayerRenderer;renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)I";

	@Inject(method = V, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/model/EquipmentClientInfo$Layer;usePlayerTexture()Z"))
	private <S> void changeId(EquipmentClientInfo.LayerType layerType, ResourceKey<EquipmentAsset> equipmentAssetId, Model<? super S> model,
		Object state, ItemStack itemStack, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
		Identifier playerTextureOverride, int outlineColor, int order, CallbackInfoReturnable<Integer> cir) {
		if (WorldRenderingSettings.INSTANCE.getItemIds() == null)
			return;

		Identifier location = itemStack.get(DataComponents.ITEM_MODEL);
		if (location == null)
			location = BuiltInRegistries.ITEM.getKey(itemStack.getItem());


		CapturedRenderingState.INSTANCE.setCurrentRenderedItem(
			WorldRenderingSettings.INSTANCE.getItemIds().applyAsInt(new NamespacedId(location.getNamespace(), location.getPath())));
	}

	@Inject(method = V, at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/entity/layers/EquipmentLayerRenderer;trimTextureLookup:Ljava/util/function/Function;"))
	private <S> void changeTrimTemp(EquipmentClientInfo.LayerType layerType, ResourceKey<EquipmentAsset> equipmentAssetId,
		Model<? super S> model, Object state, ItemStack itemStack, PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
		int lightCoords, Identifier playerTextureOverride, int outlineColor, int order, CallbackInfoReturnable<Integer> cir,
		@Local ArmorTrim armorTrim) {
		if (WorldRenderingSettings.INSTANCE.getItemIds() == null)
			return;

		// Path is like "trims/color_palettes/gold", we only want the material name to get 'trim_gold' for example.
		String palettePath = armorTrim.material().value().paletteId().getPath();
		String material = palettePath.substring(palettePath.lastIndexOf('/') + 1);

		EntityState.interposeItemId(WorldRenderingSettings.INSTANCE.getItemIds().applyAsInt(new NamespacedId("minecraft", "trim_" + material)));
	}

	// Calls in order: armor layers (0), trim (1), trim glint (2, only when foil).
	@Inject(method = V, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/UvMapping;I)V", ordinal = 1, shift = At.Shift.AFTER))
	private <S> void changeTrimTemp2(EquipmentClientInfo.LayerType layerType, ResourceKey<EquipmentAsset> equipmentAssetId,
		Model<? super S> model, Object state, ItemStack itemStack, PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
		int lightCoords, Identifier playerTextureOverride, int outlineColor, int order, CallbackInfoReturnable<Integer> cir) {
		EntityState.restoreItemId();
	}

	@Inject(method = V, at = @At(value = "TAIL"))
	private <S> void changeId2(EquipmentClientInfo.LayerType layerType, ResourceKey<EquipmentAsset> equipmentAssetId, Model<? super S> model,
		Object state, ItemStack itemStack, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
		Identifier playerTextureOverride, int outlineColor, int order, CallbackInfoReturnable<Integer> cir) {
		CapturedRenderingState.INSTANCE.setCurrentRenderedItem(0);
	}
}
