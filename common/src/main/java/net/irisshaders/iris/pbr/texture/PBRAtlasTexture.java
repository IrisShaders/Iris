package net.irisshaders.iris.pbr.texture;

import com.google.common.collect.ImmutableList;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.mixin.texture.SpriteContentsAccessor;
import net.irisshaders.iris.mixin.texture.SpriteContentsAnimatedTextureAccessor;
import net.irisshaders.iris.mixin.texture.SpriteContentsFrameInfoAccessor;
import net.irisshaders.iris.mixin.texture.SpriteContentsTickerAccessor;
import net.irisshaders.iris.mixin.texture.TextureAtlasAccessor;
import net.irisshaders.iris.pbr.loader.AtlasPBRLoader.PBRTextureAtlasSprite;
import net.irisshaders.iris.platform.IrisPlatformHelpers;
import net.irisshaders.iris.vertices.ImmediateState;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteContents.FrameInfo;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PBRAtlasTexture implements TextureHandle, PBRDumpable, AutoCloseable {
	protected final TextureAtlas atlasTexture;
	protected final PBRType type;
	protected final Identifier location;
	protected final Map<Identifier, PBRTextureAtlasSprite> texturesByNameToAdd = new HashMap<>();
	protected Map<Identifier, PBRTextureAtlasSprite> texturesByName = new HashMap<>();
	protected int width;
	protected int height;
	private List<PBRTextureAtlasSprite> sprites = List.of();
	private List<SpriteContents.AnimationState> animatedTexturesStates = List.of();
	private @Nullable TextureResources texture;
	private GpuBuffer spriteUbos;
	private int mipLevelCount;
	private GpuTextureView[] mipViews = new GpuTextureView[0];
	private int maxMipLevel;

	public PBRAtlasTexture(TextureAtlas atlasTexture, PBRType type) {
		this.atlasTexture = atlasTexture;
		this.type = type;
		location = Identifier.fromNamespaceAndPath(atlasTexture.location().getNamespace(),
			atlasTexture.location().getPath().replace(".png", "") + type.getSuffix() + ".png");
	}

	public static void syncAnimation(SpriteContents.AnimationState source, SpriteContents.AnimationState target) {
		SpriteContentsTickerAccessor sourceAccessor = (SpriteContentsTickerAccessor) source;
		List<FrameInfo> sourceFrames = ((SpriteContentsAnimatedTextureAccessor) sourceAccessor.getAnimationInfo()).getFrames();

		long ticks = sourceAccessor.getSubFrame();
		for (int f = 0; f < sourceAccessor.getFrame(); f++) {
			ticks += ((SpriteContentsFrameInfoAccessor) (Object) sourceFrames.get(f)).getTime();
		}

		SpriteContentsTickerAccessor targetAccessor = (SpriteContentsTickerAccessor) target;
		List<FrameInfo> targetFrames = ((SpriteContentsAnimatedTextureAccessor) targetAccessor.getAnimationInfo()).getFrames();

		long cycleTime = 0;
		for (FrameInfo frame : targetFrames) {
			cycleTime += ((SpriteContentsFrameInfoAccessor) (Object) frame).getTime();
		}
		ticks %= cycleTime;

		int targetFrame = 0;
		while (true) {
			int time = ((SpriteContentsFrameInfoAccessor) (Object) targetFrames.get(targetFrame)).getTime();
			if (ticks >= time) {
				targetFrame++;
				ticks -= time;
			} else {
				break;
			}
		}

		targetAccessor.setFrame(targetFrame);
		targetAccessor.setSubFrame((int) ticks);
	}

	protected static void dumpSpriteNames(Path dir, String fileName, Map<Identifier, PBRTextureAtlasSprite> sprites) {
		Path path = dir.resolve(fileName + ".txt");
		try (BufferedWriter writer = Files.newBufferedWriter(path)) {
			for (Map.Entry<Identifier, PBRTextureAtlasSprite> entry : sprites.entrySet().stream().sorted(Map.Entry.comparingByKey())
				.toList()) {
				PBRTextureAtlasSprite sprite = entry.getValue();
				writer.write(String.format(Locale.ROOT, "%s\tx=%d\ty=%d\tw=%d\th=%d%n", entry.getKey(), sprite.getX(), sprite.getY(),
					sprite.contents().width(), sprite.contents().height()));
			}
		} catch (IOException e) {
			Iris.logger.warn("Failed to write file {}", path, e);
		}
	}

	public PBRType getType() {
		return type;
	}

	public Identifier getAtlasId() {
		return location;
	}

	public void addSprite(PBRTextureAtlasSprite sprite) {
		PBRTextureAtlasSprite previous = texturesByNameToAdd.put(sprite.contents().name(), sprite);
		if (previous != null && previous != sprite) {
			previous.close();
		}
	}

	@Nullable
	public PBRTextureAtlasSprite getSprite(Identifier id) {
		return texturesByName.get(id);
	}

	public boolean tryUpload(int atlasWidth, int atlasHeight, int mipLevel) {
		try {
			upload(atlasWidth, atlasHeight, mipLevel);
			return true;
		} catch (Throwable t) {
			if (IrisPlatformHelpers.getInstance().isDevelopmentEnvironment()) {
				t.printStackTrace();
			}
			return false;
		}
	}

	private void createTexture(int newWidth, int newHeight, int newMipLevel) {
		Iris.logger.info("Created: {}x{}x{} {}-atlas", newWidth, newHeight, newMipLevel, this.location);
		GpuDevice device = RenderSystem.getDevice();
		GpuTexture texture = device.createTexture(this.location::toString, 15, GpuFormat.RGBA8_UNORM, newWidth, newHeight, 1, newMipLevel + 1);
		try {
			GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
			this.texture = new TextureResources(texture, device.createTextureView(texture), sampler);
		} catch (RuntimeException | Error e) {
			texture.close();
			throw e;
		}
		this.width = newWidth;
		this.height = newHeight;
		this.maxMipLevel = newMipLevel;
		this.mipLevelCount = newMipLevel + 1;
		this.mipViews = new GpuTextureView[this.mipLevelCount];
		int rgba = this.type.getDefaultValue();
		device.createCommandEncoder().clearColorTexture(texture,
			new Vector4f((rgba >> 24 & 0xFF) / 255.0f, (rgba >> 16 & 0xFF) / 255.0f, (rgba >> 8 & 0xFF) / 255.0f, (rgba & 0xFF) / 255.0f));

		for (int level = 0; level <= this.maxMipLevel; level++) {
			this.mipViews[level] = device.createTextureView(texture, level, 1);
		}
	}

	public void clearTextureData() {
		this.releaseTextures();
		for (PBRTextureAtlasSprite sprite : this.texturesByName.values()) {
			PBRSpriteHolder holder = ((SpriteContentsExtension) sprite.getBaseSprite().contents()).getPBRHolder();
			if (holder != null) {
				if (type == PBRType.NORMAL && holder.getNormalSprite() == sprite) {
					holder.setNormalSprite(null);
				} else if (type == PBRType.SPECULAR && holder.getSpecularSprite() == sprite) {
					holder.setSpecularSprite(null);
				}
			}
			sprite.close();
		}
		this.sprites = List.of();
		this.texturesByName = Map.of();
	}

	public void upload(int atlasWidth, int atlasHeight, int mipLevel) {
		this.clearTextureData();
		this.createTexture(atlasWidth, atlasHeight, mipLevel);
		this.texturesByName = Map.copyOf(texturesByNameToAdd);
		this.texturesByNameToAdd.clear();

		ImmutableList.Builder<PBRTextureAtlasSprite> spritesBuilder = ImmutableList.builder();
		int animatedSpriteCount = 0;

		for (PBRTextureAtlasSprite sprite : texturesByName.values()) {
			spritesBuilder.add(sprite);
			if (sprite.isAnimated()) {
				animatedSpriteCount++;
			}
		}

		this.sprites = spritesBuilder.build();
		if (animatedSpriteCount > 0) {
			List<SpriteContents.AnimationState> animationStates = new ArrayList<>(animatedSpriteCount);
			this.animatedTexturesStates = animationStates;
			Map<SpriteContents.AnimatedTexture, SpriteContents.AnimationState> baseStates = new IdentityHashMap<>();
			for (SpriteContents.AnimationState state : ((TextureAtlasAccessor) this.atlasTexture).getAnimatedTexturesStates()) {
				baseStates.put(((SpriteContentsTickerAccessor) state).getAnimationInfo(), state);
			}
			int spriteUboSize = Mth.roundToward(SpriteContents.UBO_SIZE,
				RenderSystem.getDevice().getDeviceInfo().limits().minUniformOffsetAlignment());
			int uboBlockSize = spriteUboSize * this.mipLevelCount;
			ByteBuffer spriteUboBuffer = MemoryUtil.memAlloc(animatedSpriteCount * uboBlockSize);
			try {
				int animationIndex = 0;
				for (TextureAtlasSprite sprite : this.sprites) {
					if (sprite.isAnimated()) {
						sprite.uploadSpriteUbo(spriteUboBuffer, animationIndex * uboBlockSize, this.maxMipLevel, this.width, this.height,
							spriteUboSize);
						animationIndex++;
					}
				}
				this.spriteUbos = RenderSystem.getDevice().createBuffer(() -> this.location + " sprite UBOs PBR", 128, spriteUboBuffer);
			} finally {
				MemoryUtil.memFree(spriteUboBuffer);
			}

			int animationIndex = 0;

			for (PBRTextureAtlasSprite sprite : this.sprites) {
				if (sprite.isAnimated()) {
					SpriteContents.AnimationState animationState = sprite.createAnimationState(
						this.spriteUbos.slice(animationIndex * uboBlockSize, uboBlockSize), spriteUboSize);
					animationIndex++;
					if (animationState != null) {
						animationStates.add(animationState);
						var baseState = baseStates.get(((SpriteContentsAccessor) sprite.getBaseSprite().contents()).getAnimatedTexture());
						if (baseState != null) {
							syncAnimation(baseState, animationState);
						}
					}
				}
			}
		}

		this.uploadInitialContents();
		if (SharedConstants.DEBUG_DUMP_TEXTURE_ATLAS) {
			Path dumpDir = TextureUtil.getDebugTexturePath();

			try {
				Files.createDirectories(dumpDir);
				this.dumpContents(this.location, dumpDir);
			} catch (IOException var13) {
				Iris.logger.warn("Failed to dump atlas contents to {}", dumpDir);
			}
		}

		PBRAtlasHolder pbrHolder = ((TextureAtlasExtension) atlasTexture).getOrCreatePBRHolder();

		switch (type) {
			case NORMAL:
				pbrHolder.setNormalAtlas(this);
				break;
			case SPECULAR:
				pbrHolder.setSpecularAtlas(this);
				break;
		}
		for (PBRTextureAtlasSprite sprite : this.sprites) {
			PBRSpriteHolder holder = ((SpriteContentsExtension) sprite.getBaseSprite().contents()).getOrCreatePBRHolder();
			if (type == PBRType.NORMAL) {
				holder.setNormalSprite(sprite);
			} else {
				holder.setSpecularSprite(sprite);
			}
		}
	}

	private void uploadInitialContents() {
		GpuDevice device = RenderSystem.getDevice();
		int spriteUboSize = Mth.roundToward(SpriteContents.UBO_SIZE, device.getDeviceInfo().limits().minUniformOffsetAlignment());
		int uboBlockSize = spriteUboSize * this.mipLevelCount;
		GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST, true);
		List<PBRTextureAtlasSprite> staticSprites = this.sprites.stream().filter(sprite -> !sprite.isAnimated()).toList();
		if (staticSprites.isEmpty()) {
			this.uploadAnimationFrames();
			return;
		}

		List<GpuTextureView[]> scratchTextures = new ArrayList<>();
		List<GpuTexture> scratchImages = new ArrayList<>();
		ByteBuffer buffer = MemoryUtil.memAlloc(staticSprites.size() * uboBlockSize);
		boolean previousIgnore = ImmediateState.temporarilyIgnorePass;
		ImmediateState.temporarilyIgnorePass = true;
		try {
			for (int i = 0; i < staticSprites.size(); i++) {
				TextureAtlasSprite sprite = staticSprites.get(i);
				sprite.uploadSpriteUbo(buffer, i * uboBlockSize, this.maxMipLevel, this.width, this.height, spriteUboSize);
				GpuTexture scratchTexture = device.createTexture(() -> sprite.contents().name().toString(), 5, GpuFormat.RGBA8_UNORM,
					sprite.contents().width(), sprite.contents().height(), 1, this.mipLevelCount);
				scratchImages.add(scratchTexture);
				GpuTextureView[] views = new GpuTextureView[this.mipLevelCount];
				scratchTextures.add(views);

				for (int level = 0; level <= this.maxMipLevel; level++) {
					sprite.uploadFirstFrame(scratchTexture, level);
					views[level] = device.createTextureView(scratchTexture);
				}
			}

			try (GpuBuffer ubo = device.createBuffer(() -> "SpriteAnimationInfo", 128, buffer)) {
				for (int level = 0; level < this.mipLevelCount; level++) {
					try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder()
						.createRenderPass(() -> "Animate " + this.location, RenderPassLayouts.COLOR_ONLY, this.mipViews[level])) {
						RenderSystem.bindDefaultUniforms(renderPass);
						renderPass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.ANIMATE_SPRITE_BLIT, renderPass.activeSubpass()));

						for (int i = 0; i < staticSprites.size(); i++) {
							renderPass.setUniform("Sprite", scratchTextures.get(i)[level], sampler);
							renderPass.setUniform("SpriteAnimationInfo", ubo.slice(i * uboBlockSize + level * spriteUboSize, SpriteContents.UBO_SIZE));
							renderPass.draw(6, 1, 0, 0);
						}
					}
				}
			}
		} finally {
			ImmediateState.temporarilyIgnorePass = previousIgnore;
			MemoryUtil.memFree(buffer);
			for (GpuTextureView[] views : scratchTextures) {
				for (GpuTextureView view : views) {
					if (view != null) {
						view.close();
					}
				}
			}
			scratchImages.forEach(GpuTexture::close);
		}

		this.uploadAnimationFrames();
	}

	public void cycleAnimationFrames() {
		if (this.texture != null) {
			for (SpriteContents.AnimationState animationState : this.animatedTexturesStates) {
				animationState.tick();
			}

			this.uploadAnimationFrames();
		}
	}

	private void uploadAnimationFrames() {
		if (this.animatedTexturesStates.stream().anyMatch(SpriteContents.AnimationState::needsToDraw)) {
			for (int level = 0; level <= this.maxMipLevel; level++) {
				try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder()
					.createRenderPass(() -> "Animate " + this.location, RenderPassLayouts.COLOR_ONLY, this.mipViews[level])) {
					RenderSystem.bindDefaultUniforms(renderPass);

					for (SpriteContents.AnimationState animationState : this.animatedTexturesStates) {
						if (animationState.needsToDraw()) {
							animationState.drawToAtlas(renderPass, animationState.getDrawUbo(level));
						}
					}
				}
			}
		}
	}

	public void releaseTextures() {
		PBRAtlasHolder pbrHolder = ((TextureAtlasExtension) atlasTexture).getPBRHolder();
		if (pbrHolder != null) {
			if (type == PBRType.NORMAL && pbrHolder.getNormalAtlas() == this) {
				pbrHolder.setNormalAtlas(null);
			} else if (type == PBRType.SPECULAR && pbrHolder.getSpecularAtlas() == this) {
				pbrHolder.setSpecularAtlas(null);
			}
		}

		for (GpuTextureView view : this.mipViews) {
			if (view != null) {
				view.close();
			}
		}
		this.mipViews = new GpuTextureView[0];

		this.animatedTexturesStates.forEach(SpriteContents.AnimationState::close);
		this.animatedTexturesStates = List.of();
		if (this.texture != null) {
			this.texture.close();
			this.texture = null;
		}

		if (this.spriteUbos != null) {
			this.spriteUbos.close();
			this.spriteUbos = null;
		}
	}

	@Override
	public void close() {
		this.clearTextureData();
		this.texturesByNameToAdd.values().forEach(TextureAtlasSprite::close);
		this.texturesByNameToAdd.clear();
	}

	@Override
	public GpuTextureView textureView() {
		return this.texture.textureView();
	}

	@Override
	public GpuSampler sampler() {
		return this.texture.sampler();
	}

	@Override
	public void dumpContents(Identifier id, Path path) {
		String string = id.toDebugFileName();
		TextureUtil.writeAsPNG(path, string, this.texture.texture(), this.maxMipLevel, i -> i);
		dumpSpriteNames(path, string, this.texturesByName);
	}

	@Override
	public Identifier getDefaultDumpLocation() {
		return location;
	}
}
