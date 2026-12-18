# Resource-pack HUD shader compatibility: CustomiZer

CustomiZer is a server-side Minecraft content creation framework for custom items,
tools, entities, user interfaces and game mechanics. ShaderGUI uses generated core
text vertex shaders, custom font glyphs and the vanilla HUD text path to implement
interactive screen-space interfaces, without requiring a separate client mod.

The compatibility implementation preserves vanilla GUI vertex formats and pass
routing during HUD extraction and drawing when the generated ShaderGUI shader is
detected and Iris shaders are active. World and shadow pipelines retain normal Iris
routing. State guards restore previous values on exit, including exceptions.

## Configuration

Optional keys in iris.properties (defaults shown):

```properties
customizerShaderGuiEnabled=true
customizerShaderGuiPreserveFormats=true
customizerShaderGuiProtectComposition=true
customizerShaderGuiDiagnostics=true
customizerShaderGuiMaxDiagnosticEvents=64
```

## Verification

Use Minecraft 26.3, Fabric Loader 0.20.1, compatible Sodium and Iris. Join a
CustomiZer server using ShaderGUI and accept the resource pack. Enable an Iris
shader pack, open the same UI with shaders on and off, and compare the HUD and world.

The experimental fork based on Iris 1.12.3 was reported working by its maintainer
with Complementary Reimagined r5.10.1 on OpenGL. The client log confirmed the generated
shader signature and GUI font, original GUI text pipeline with shaders active,
and normal Iris TEXT and SHADOW_TEXT routing for world text. The log also showed
world and color finalization before GUI drawing. This is one successful reported
client test, not a controlled A/B reproduction proving the root cause or the necessity
of each individual guard.

Automated tests cover shader signature matching, setting defaults and overrides,
GUI scope restoration, frame order and a 256-case state matrix. The fork also passed
a static interface comparison against the vanilla 26.3 text shader.

World-space DISPLAY_ENTITY panels, other shader packs, Vulkan and NeoForge remain
unverified. A general scoped vanilla HUD shader compatibility mechanism may be
preferable to plugin-specific detection. No fork branding, distribution changes or
external publishing workflows are included.
