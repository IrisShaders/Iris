package net.irisshaders.iris.pathways;

import com.mojang.renderpearl.util.dx.COMUnknown;
import com.mojang.renderpearl.util.dx.DXUtils;
import com.mojang.renderpearl.util.dx.IID;
import com.mojang.renderpearl.util.dx.OutPtrHelper;
import com.mojang.renderpearl.util.dx.dxgi.DXGIObject;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

public class DXGIFactory5Iris extends DXGIObject {
	private static final int DXGI_ERROR_NOT_FOUND = 0x887A0002;
	private static final int DXGI_ADAPTER_FLAG_SOFTWARE = 2;
	private static final int AMD_VENDOR_ID = 0x1002;

	private static final long ADAPTER_DESC1_SIZE = 312L;
	private static final long ADAPTER_DESC1_VENDOR_ID = 256L;
	private static final long ADAPTER_DESC1_FLAGS = 304L;

	private static final MethodHandle createDxgiFactory2 = loadStaticFunction("CreateDXGIFactory2",
		FunctionDescriptor.of(COMUnknown.Types.HRESULT, COMUnknown.Types.UINT32.withName("Flags"), COMUnknown.Types.IID_PTR,
			COMUnknown.Types.COM_OUTPTR.withName("ppFactory")));

	private final MethodHandle enumAdapters1 = this.vtable(12L,
		FunctionDescriptor.of(COMUnknown.Types.HRESULT, COMUnknown.Types.SELF_PTR, COMUnknown.Types.UINT32.withName("Adapter"),
			COMUnknown.Types.COM_OUTPTR.withName("ppAdapter")));

	private DXGIFactory5Iris(final MemorySegment address) {
		super(address);
	}

	public static DXGIFactory5Iris create() {
		try (OutPtrHelper outPtr = new OutPtrHelper()) {
			DXUtils.crashIfFailure((int) createDxgiFactory2.invokeExact((int) 0, (MemorySegment) outPtr.allocate(IID.IDXGIFactory5),
				(MemorySegment) outPtr.target()));

			return new DXGIFactory5Iris(outPtr.result());
		} catch (Throwable e) {
			throw new RuntimeException(e);
		}
	}

	public boolean hasAMDAdapter() {
		try (Arena arena = Arena.ofConfined(); OutPtrHelper outPtr = new OutPtrHelper()) {

			MemorySegment desc = arena.allocate(ADAPTER_DESC1_SIZE, 8L);

			for (int index = 0; ; index++) {
				int result = (int) this.enumAdapters1.invokeExact((MemorySegment) this.address(), (int) index,
					(MemorySegment) outPtr.target());

				if (result == DXGI_ERROR_NOT_FOUND) {
					return false;
				}

				DXUtils.crashIfFailure(result);

				try (Adapter1 adapter = new Adapter1(outPtr.result())) {
					adapter.getDesc1(desc);

					int vendorId = desc.get(ValueLayout.JAVA_INT, ADAPTER_DESC1_VENDOR_ID);

					int flags = desc.get(ValueLayout.JAVA_INT, ADAPTER_DESC1_FLAGS);

					if (vendorId == AMD_VENDOR_ID && (flags & DXGI_ADAPTER_FLAG_SOFTWARE) == 0) {
						return true;
					}
				}
			}
		} catch (Throwable e) {
			throw new RuntimeException(e);
		}
	}

	private static final class Adapter1 extends DXGIObject {
		private final MethodHandle getDesc1 = this.vtable(10L,
			FunctionDescriptor.of(COMUnknown.Types.HRESULT, COMUnknown.Types.SELF_PTR, COMUnknown.Types.POINTER.withName("pDesc")));

		private Adapter1(final MemorySegment address) {
			super(address);
		}

		private void getDesc1(final MemorySegment desc) throws Throwable {
			DXUtils.crashIfFailure((int) this.getDesc1.invokeExact((MemorySegment) this.address(), (MemorySegment) desc));
		}
	}
}
