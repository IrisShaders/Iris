package net.irisshaders.iris.pathways;

import com.mojang.renderpearl.util.PlatformUtil;
import com.mojang.renderpearl.util.dx.dxgi.DXGIFactory5;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.helpers.OptionalBoolean;

import java.io.IOException;
import java.nio.file.Path;

public class DXGIDetector {
	// copied from DXGI mojang
	private static boolean environmentMeetsBasicRequirements() {
		if (!PlatformUtil.IS_WINDOWS) {
			return false;
		}

		if (PlatformUtil.IS_AARCH64) {
			return false;
		}

		boolean dllLoadFailed = false;
		Path sys32 = Path.of(System.getenv("SystemRoot"), "System32");

		try {
			System.load(sys32.resolve("dxgi.dll").toAbsolutePath().toString());
		} catch (Throwable e) {
			Iris.logger.error("Failed to load DXGI", e);
			dllLoadFailed = true;
		}

		try {
			System.load(sys32.resolve("d3d12.dll").toAbsolutePath().toString());
		} catch (Throwable e) {
			Iris.logger.error("Failed to load D3D12", e);
			dllLoadFailed = true;
		}

		return !dllLoadFailed;
	}

	public static void detectAMDDevice() {
		if (!environmentMeetsBasicRequirements()) return;

		try (var factory = DXGIFactory5Iris.create()) {
		    if (factory.hasAMDAdapter()) {
				System.out.println("[Iris] detected an AMD device via DXGI this first time; will use the actual result on next launch");
				Iris.getIrisConfig().setAMDWorkaroundNeeded(OptionalBoolean.TRUE);
			} else {
				Iris.getIrisConfig().setAMDWorkaroundNeeded(OptionalBoolean.FALSE);
			}
			Iris.getIrisConfig().save();
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}
}
