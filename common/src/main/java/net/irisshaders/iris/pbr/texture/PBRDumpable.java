package net.irisshaders.iris.pbr.texture;

import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.nio.file.Path;

public interface PBRDumpable {
	void dumpContents(Identifier id, Path path) throws IOException;

	Identifier getDefaultDumpLocation();
}
