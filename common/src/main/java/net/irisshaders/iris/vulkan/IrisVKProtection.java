package net.irisshaders.iris.vulkan;

import net.irisshaders.iris.platform.IrisPlatformHelpers;
import org.lwjgl.sdl.SDLMessageBox;
import org.lwjgl.sdl.SDL_MessageBoxButtonData;
import org.lwjgl.sdl.SDL_MessageBoxData;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.file.Files;

public class IrisVKProtection {
	public static void check() {
		if (Files.exists(IrisPlatformHelpers.getInstance().getGameDir().resolve("iris_vkcrash"))) {
			try {
				if (Integer.parseInt(Files.readString(IrisPlatformHelpers.getInstance().getGameDir().resolve("iris_vkcrash"))) >= 2) {
					var data = SDL_MessageBoxData.calloc();
					var buttons = SDL_MessageBoxButtonData.calloc(2);
					buttons.get(0).buttonID(0).text(MemoryUtil.memUTF8("Keep Vulkan")).flags(SDLMessageBox.SDL_MESSAGEBOX_BUTTON_ESCAPEKEY_DEFAULT);
					buttons.get(1).buttonID(1).text(MemoryUtil.memUTF8("Switch to OpenGL")).flags(SDLMessageBox.SDL_MESSAGEBOX_BUTTON_RETURNKEY_DEFAULT);
					data.buttons(buttons);
					data.flags(SDLMessageBox.SDL_MESSAGEBOX_ERROR);
					data.message(MemoryUtil.memUTF8("Iris has detected multiple crashes caused by your GPU on Vulkan. Would you like to switch to OpenGL, to attempt to solve this?"));
					data.title(MemoryUtil.memUTF8("Vulkan crashed!"));
					var buff = MemoryUtil.memAllocInt(1);
					if (!SDLMessageBox.SDL_ShowMessageBox(data, buff)) {
						throw new IllegalStateException("how?");
					}

					if (buff.get(0) == 1) {
						var lines = Files.readAllLines(IrisPlatformHelpers.getInstance().getGameDir().resolve("options.txt"));
						lines.replaceAll(line -> line.startsWith("preferredGraphicsBackend:")
							? "preferredGraphicsBackend:\"opengl\""
							: line);
						Files.write(IrisPlatformHelpers.getInstance().getGameDir().resolve("options.txt"), lines);
						weAreSafeNow();
					} else {
						weAreSafeNow();
						return;
					}
				}
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
		}
	}

	public static void onVKCrash() {
		if (!Files.exists(IrisPlatformHelpers.getInstance().getGameDir().resolve("iris_vkcrash"))) {
			try {
				Files.writeString(IrisPlatformHelpers.getInstance().getGameDir().resolve("iris_vkcrash"), "1");
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
		} else {
			try {
				Files.writeString(IrisPlatformHelpers.getInstance().getGameDir().resolve("iris_vkcrash"), String.valueOf(Integer.parseInt(Files.readString(IrisPlatformHelpers.getInstance().getGameDir().resolve("iris_vkcrash"))) + 1));
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
		}
	}

	public static void weAreSafeNow() {
		try {
			Files.deleteIfExists(IrisPlatformHelpers.getInstance().getGameDir().resolve("iris_vkcrash"));
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}
}
