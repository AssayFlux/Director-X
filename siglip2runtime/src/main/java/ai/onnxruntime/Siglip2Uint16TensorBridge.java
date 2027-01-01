package ai.onnxruntime;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import androidx.annotation.Keep;

/**
 * Minimal UINT16 tensor bridge for the ONNX Runtime Java API.
 *
 * ONNX Runtime 1.28 maps UINT16 tensor metadata to the INT16 Java carrier,
 * but its public tensor factory does not expose UINT16 creation. This class
 * wraps a C-API OrtValue created with the exact UINT16 ONNX element type.
 */
@Keep
public final class Siglip2Uint16TensorBridge {
    static {
        System.loadLibrary("siglip2_tensor_bridge");
    }

    private Siglip2Uint16TensorBridge() {}

    public static OnnxTensor create(
            OrtEnvironment environment,
            ByteBuffer source,
            long[] shape) {
        if (environment == null || source == null || shape == null) {
            throw new IllegalArgumentException("Environment, data and shape are required");
        }
        if (!source.isDirect()) {
            throw new IllegalArgumentException("UINT16 tensor data must use a direct ByteBuffer");
        }
        long elements = 1L;
        for (long dimension : shape) {
            if (dimension <= 0L || elements > Long.MAX_VALUE / dimension) {
                throw new IllegalArgumentException("Invalid UINT16 tensor shape");
            }
            elements *= dimension;
        }
        long requiredBytes = Math.multiplyExact(elements, 2L);
        ByteBuffer data = source.slice().order(ByteOrder.nativeOrder());
        if (data.remaining() != requiredBytes) {
            throw new IllegalArgumentException(
                    "UINT16 buffer size mismatch: expected " + requiredBytes
                            + " bytes, got " + data.remaining());
        }
        long valueHandle = createUint16TensorNative(data, shape.clone());
        if (valueHandle == 0L) {
            throw new IllegalStateException("ONNX Runtime failed to create a UINT16 tensor");
        }
        TensorInfo info = new TensorInfo(
                shape.clone(),
                OnnxJavaType.INT16,
                TensorInfo.OnnxTensorType.ONNX_TENSOR_ELEMENT_DATA_TYPE_UINT16);
        return new OnnxTensor(
                valueHandle,
                environment.defaultAllocator.handle,
                info,
                data,
                false);
    }

    private static native long createUint16TensorNative(ByteBuffer data, long[] shape);
}
