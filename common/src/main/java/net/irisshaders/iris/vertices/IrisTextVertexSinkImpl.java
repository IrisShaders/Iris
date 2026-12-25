package net.irisshaders.iris.vertices;

import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.irisshaders.iris.api.v0.IrisTextVertexSink;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.irisshaders.iris.vertices.views.QuadView;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.function.IntFunction;

import static net.irisshaders.iris.vertices.IrisVertexFormats.MID_TEXTURE_ATTRIBUTE;
import static net.irisshaders.iris.vertices.IrisVertexFormats.TANGENT_ATTRIBUTE;

public class IrisTextVertexSinkImpl implements IrisTextVertexSink {
	static final VertexFormat format = IrisVertexFormats.GLYPH;
	private static final int STRIDE = IrisVertexFormats.GLYPH.getVertexSize();
	private static final int OFFSET_POSITION = getOffset("Position");
	private static final int OFFSET_COLOR = getOffset("Color");
	private static final int OFFSET_TEXTURE = getOffset("UV0");
	private static final int OFFSET_MID_TEXTURE = getOffset(MID_TEXTURE_ATTRIBUTE);
	private static final int OFFSET_LIGHT = getOffset("UV2");
	private static final int OFFSET_NORMAL = getOffset("Normal");
	private static final int OFFSET_TANGENT = getOffset(TANGENT_ATTRIBUTE);
	private final ByteBuffer buffer;
	private final TextQuadView quad = new TextQuadView();
	private final Vector3f saveNormal = new Vector3f();
	private int vertexCount;
	private long elementOffset;
	private float uSum;
	private float vSum;

	public IrisTextVertexSinkImpl(int maxQuadCount, IntFunction<ByteBuffer> buffer) {
		this.buffer = buffer.apply(format.getVertexSize() * 4 * maxQuadCount);
		this.elementOffset = MemoryUtil.memAddress(this.buffer);
	}

	private static int getOffset(String name) {
		var element = IrisVertexFormats.GLYPH.getElement(name);
		if (element == null)
			throw new IllegalArgumentException("Cannot find element " + name);
		return element.offset();
	}

	@Override
	public VertexFormat getUnderlyingVertexFormat() {
		return format;
	}

	@Override
	public ByteBuffer getUnderlyingByteBuffer() {
		return buffer;
	}

	@Override
	public void quad(float minX, float minY, float maxX, float maxY, float z, int color, float minU, float minV, float maxU, float maxV,
		int light) {
		vertex(minX, minY, z, color, minU, minV, light);
		vertex(minX, maxY, z, color, minU, maxV, light);
		vertex(maxX, maxY, z, color, maxU, maxV, light);
		vertex(maxX, minY, z, color, maxU, minV, light);
	}

	private void vertex(float x, float y, float z, int color, float u, float v, int light) {
		vertexCount++;
		uSum += u;
		vSum += v;

		long ptr = elementOffset;

		MemoryUtil.memPutFloat(ptr + OFFSET_POSITION, x);
		MemoryUtil.memPutFloat(ptr + OFFSET_POSITION + 4, y);
		MemoryUtil.memPutFloat(ptr + OFFSET_POSITION + 8, z);

		MemoryUtil.memPutInt(ptr + OFFSET_COLOR, color);

		MemoryUtil.memPutFloat(ptr + OFFSET_TEXTURE, u);
		MemoryUtil.memPutFloat(ptr + OFFSET_TEXTURE + 4, v);

		MemoryUtil.memPutInt(ptr + OFFSET_LIGHT, light);

		MemoryUtil.memPutShort(ptr + 32, (short) CapturedRenderingState.INSTANCE.getCurrentRenderedEntity());
		MemoryUtil.memPutShort(ptr + 34, (short) CapturedRenderingState.INSTANCE.getCurrentRenderedBlockEntity());
		MemoryUtil.memPutShort(ptr + 36, (short) CapturedRenderingState.INSTANCE.getCurrentRenderedItem());

		if (vertexCount == 4) {
			// TODO: compute this at the head of quad()
			vertexCount = 0;
			uSum *= 0.25f;
			vSum *= 0.25f;
			quad.setup(elementOffset, IrisVertexFormats.GLYPH.getVertexSize());

			NormalHelper.computeFaceNormal(saveNormal, quad);
			float normalX = saveNormal.x;
			float normalY = saveNormal.y;
			float normalZ = saveNormal.z;
			int normal = NormI8.pack(normalX, normalY, normalZ, 0.0F);

			int tangent = NormalHelper.computeTangent(normalX, normalY, normalZ, quad);

			for (long vertex = 0; vertex < 4; vertex++) {
				MemoryUtil.memPutFloat(ptr + OFFSET_MID_TEXTURE - STRIDE * vertex, uSum);
				MemoryUtil.memPutFloat(ptr + (OFFSET_MID_TEXTURE + 4) - STRIDE * vertex, vSum);
				MemoryUtil.memPutInt(ptr + OFFSET_NORMAL - STRIDE * vertex, normal);
				MemoryUtil.memPutInt(ptr + OFFSET_TANGENT - STRIDE * vertex, tangent);
			}

			uSum = 0;
			vSum = 0;
		}

		buffer.position(buffer.position() + STRIDE);
		elementOffset += STRIDE;
	}

	static class TextQuadView implements QuadView {
		long writePointer;
		int stride;

		public TextQuadView() {

		}

		public void setup(long writePointer, int stride) {
			this.writePointer = writePointer;
			this.stride = stride;
		}

		public float x(int index) {
			return MemoryUtil.memGetFloat(writePointer - stride * (3L - index));
		}

		public float y(int index) {
			return MemoryUtil.memGetFloat(writePointer + 4 - stride * (3L - index));
		}

		public float z(int index) {
			return MemoryUtil.memGetFloat(writePointer + 8 - stride * (3L - index));
		}

		public float u(int index) {
			return MemoryUtil.memGetFloat(writePointer + OFFSET_TEXTURE - stride * (3L - index));
		}

		public float v(int index) {
			return MemoryUtil.memGetFloat(writePointer + OFFSET_TEXTURE + 4 - stride * (3L - index));
		}
	}
}
