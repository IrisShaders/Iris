package net.irisshaders.iris.pbr.loader;

import net.irisshaders.iris.pbr.texture.PBRType;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;

public class SimplePBRLoader implements PBRTextureLoader<Identifier> {
	@Override
	public void load(Identifier location, ResourceManager resourceManager, PBRTextureConsumer pbrTextureConsumer) {
		TextureResources normalTexture = createPBRTexture(location, resourceManager, PBRType.NORMAL);
		if (normalTexture != null) {
			pbrTextureConsumer.acceptNormalTexture(normalTexture);
		}
		TextureResources specularTexture = createPBRTexture(location, resourceManager, PBRType.SPECULAR);
		if (specularTexture != null) {
			pbrTextureConsumer.acceptSpecularTexture(specularTexture);
		}
	}

	@Nullable
	protected TextureResources createPBRTexture(Identifier imageLocation, ResourceManager resourceManager, PBRType pbrType) {
		Identifier pbrImageLocation = imageLocation.withPath(pbrType::appendSuffix);
		TextureProvider2d provider = TextureProvider2d.INSTANCE;
		try (TextureContents contents = provider.prepareState(resourceManager, pbrImageLocation)) {
			return provider.createTexture(contents, pbrImageLocation);
		} catch (IOException e) {
			return null;
		}
	}
}
