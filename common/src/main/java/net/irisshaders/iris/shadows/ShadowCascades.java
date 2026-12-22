package net.irisshaders.iris.shadows;

import com.mojang.blaze3d.systems.RenderSystem;
import net.irisshaders.iris.helpers.MatrixUtils;
import net.irisshaders.iris.shaderpack.properties.ShadowCascadeSettings;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix3d;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4i;

/**
 * The sun's shadow map split into up to four cascades, each drawn into its own square tile of the one shadow map.
 * With more than one cascade the map is a grid of two by two tiles, cascade {@code i} in column {@code i % 2} and
 * row {@code i / 2}, each half the map's resolution across.
 * <p>
 * Cascade {@code i} covers the slice of the camera's view depth from the end of cascade {@code i - 1} (the near
 * plane for the first) to its own split. Its box is orthographic in the shadow camera's frame, as wide as the sphere
 * round the slice's frustum, centred on the camera moved ahead along the view by the middle of the slice: a box
 * whose size does not change as the camera turns. Its centre is snapped to whole texels of its own tile in the
 * world's frame, so a shadow stays where it is as the camera moves. It reaches its half width past the centre along
 * the way the light travels and its half width plus the pack's caster distance toward the light.
 */
public final class ShadowCascades {
	private static final float NEAR = 0.05f;

	private static int count = 1;
	private static int current = 0;
	private static final Matrix4f[] PROJECTIONS = new Matrix4f[ShadowCascadeSettings.MAX_CASCADES];
	private static final Matrix4f[] UNIFORM_PROJECTIONS = new Matrix4f[ShadowCascadeSettings.MAX_CASCADES];
	private static final Vector4f[] AREAS = new Vector4f[ShadowCascadeSettings.MAX_CASCADES];
	private static final Vector4i[] VIEWPORTS = new Vector4i[ShadowCascadeSettings.MAX_CASCADES];
	private static final Matrix4f ENCLOSING = new Matrix4f();
	private static boolean drawing = false;
	private static Frustum terrainBox;

	static {
		for (int i = 0; i < ShadowCascadeSettings.MAX_CASCADES; i++) {
			PROJECTIONS[i] = new Matrix4f();
			UNIFORM_PROJECTIONS[i] = new Matrix4f();
			AREAS[i] = new Vector4f(0.0f, 0.0f, 1.0f, 1.0f);
			VIEWPORTS[i] = new Vector4i();
		}
	}

	private ShadowCascades() {
	}

	public static void fit(ShadowCascadeSettings settings, float shadowDistance, int resolution, Matrix4fc shadowModelView,
		Matrix4fc gbufferModelView, Matrix4fc gbufferProjection, Vector3d camera) {
		count = settings.count();
		boolean zZeroToOne = RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();
		int tile = resolution / 2;

		Matrix3d rotation = new Matrix3d().set(shadowModelView);
		Vector3d translation = new Vector3d(shadowModelView.m30(), shadowModelView.m31(), shadowModelView.m32());
		// The shadow camera's translation is the rotated offset of the snapped grid cell from the camera, so the
		// world point at its origin is the camera less that offset. Its place in the light's frame is what moves a
		// world point's place there as the grid cell changes.
		Vector3d offset = rotation.transformTranspose(new Vector3d(translation));
		Vector3d anchorInLight = rotation.transform(new Vector3d(camera).sub(offset));

		Vector3f forward = gbufferModelView.positiveZ(new Vector3f()).negate().normalize();
		double tanX = 1.0 / gbufferProjection.m00();
		double tanY = 1.0 / gbufferProjection.m11();
		double cornerSquared = tanX * tanX + tanY * tanY;

		float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY;
		float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
		float nearest = Float.POSITIVE_INFINITY, farthest = Float.NEGATIVE_INFINITY;
		float start = NEAR;

		for (int i = 0; i < count; i++) {
			float end = settings.splitEnd(i, shadowDistance);
			double middle = 0.5 * (start + end);
			float halfWidth = (float) Math.sqrt(0.25 * (end - start) * (end - start) + cornerSquared * end * end);
			start = end;

			Vector3f centre = shadowModelView.transformPosition(new Vector3f(forward).mul((float) middle));
			double texel = 2.0 * halfWidth / tile;
			float x = (float) (Math.floor((centre.x + anchorInLight.x) / texel + 0.5) * texel - anchorInLight.x);
			float y = (float) (Math.floor((centre.y + anchorInLight.y) / texel + 0.5) * texel - anchorInLight.y);
			float zNear = -(centre.z + halfWidth + settings.casterDistance());
			float zFar = -(centre.z - halfWidth);

			PROJECTIONS[i].setOrtho(x - halfWidth, x + halfWidth, y - halfWidth, y + halfWidth, zNear, zFar, zZeroToOne);
			UNIFORM_PROJECTIONS[i].set(MatrixUtils.toMinusOneToOne(new Matrix4f(PROJECTIONS[i])));
			VIEWPORTS[i].set((i % 2) * tile, (i / 2) * tile, tile, tile);
			AREAS[i].set((float) VIEWPORTS[i].x / resolution, (float) VIEWPORTS[i].y / resolution, (float) tile / resolution,
				(float) tile / resolution);

			minX = Math.min(minX, x - halfWidth);
			maxX = Math.max(maxX, x + halfWidth);
			minY = Math.min(minY, y - halfWidth);
			maxY = Math.max(maxY, y + halfWidth);
			nearest = Math.min(nearest, zNear);
			farthest = Math.max(farthest, zFar);
		}

		ENCLOSING.setOrtho(minX, maxX, minY, maxY, nearest, farthest, zZeroToOne);
	}

	public static int count() {
		return count;
	}

	/** The cascade being drawn while the shadow pass draws one, else the first. */
	public static int current() {
		return current;
	}

	/** Whether the shadow pass is drawing cascades, so a pass onto the shadow map takes the current one's tile. */
	public static boolean drawing() {
		return drawing;
	}

	/** Starts drawing a cascade. Terrain is culled to {@code box} by section, or drawn whole where it is null. */
	public static void begin(int cascade, Frustum box) {
		current = cascade;
		drawing = true;
		terrainBox = box;
	}

	public static void end() {
		current = 0;
		drawing = false;
		terrainBox = null;
	}

	/** Whether the cascade being drawn takes only part of the shadow render list's terrain. */
	public static boolean cullsTerrain() {
		return terrainBox != null;
	}

	/** Whether the cascade being drawn takes the terrain of the section at these section coordinates. */
	public static boolean takesSection(int sectionX, int sectionY, int sectionZ) {
		return terrainBox == null || terrainBox.isVisible(new AABB(sectionX << 4, sectionY << 4, sectionZ << 4,
			(sectionX + 1) << 4, (sectionY + 1) << 4, (sectionZ + 1) << 4));
	}

	/** The cascade's projection after the shadow model view, in the device's depth range, for drawing. */
	public static Matrix4f projection(int cascade) {
		return PROJECTIONS[cascade];
	}

	/** The same with depth from -1 to 1, as {@code shadowProjection} is handed to a pack. */
	public static Matrix4fc uniformProjection(int cascade) {
		return UNIFORM_PROJECTIONS[Math.min(cascade, ShadowCascadeSettings.MAX_CASCADES - 1)];
	}

	/** The cascade's tile of the shadow map: its corner and its size, from 0 to 1 across the map. */
	public static Vector4f area(int cascade) {
		return AREAS[Math.min(cascade, ShadowCascadeSettings.MAX_CASCADES - 1)];
	}

	/** The cascade's tile in texels: x, y, width and height. */
	public static Vector4i viewport(int cascade) {
		return VIEWPORTS[cascade];
	}

	/** An orthographic projection holding every cascade's box, for culling what the shadow pass draws. */
	public static Matrix4f enclosing() {
		return ENCLOSING;
	}
}
