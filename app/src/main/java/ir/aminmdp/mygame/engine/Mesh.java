package ir.aminmdp.mygame.engine;

import android.opengl.GLES20;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

/**
 * Indexed mesh with interleaved vertex data:
 * position(3) normal(3) color(3) = 9 floats per vertex.
 */
public class Mesh {
    public static final int FLOATS_PER_VERTEX = 9;
    public static final int STRIDE = FLOATS_PER_VERTEX * 4;
    public static final int MAX_VERTICES = 65000;

    public FloatBuffer vertices;
    public ShortBuffer indices;
    public int indexCount;
    public int vertexCount;

    public Mesh(float[] verts, short[] inds) {
        vertexCount = verts.length / FLOATS_PER_VERTEX;
        indexCount = inds.length;
        ByteBuffer vb = ByteBuffer.allocateDirect(verts.length * 4);
        vb.order(ByteOrder.nativeOrder());
        vertices = vb.asFloatBuffer();
        vertices.put(verts);
        vertices.position(0);
        ByteBuffer ib = ByteBuffer.allocateDirect(inds.length * 2);
        ib.order(ByteOrder.nativeOrder());
        indices = ib.asShortBuffer();
        indices.put(inds);
        indices.position(0);
    }

    public void draw(int aPos, int aNormal, int aColor) {
        vertices.position(0);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, STRIDE, vertices);
        vertices.position(3);
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, STRIDE, vertices);
        vertices.position(6);
        GLES20.glVertexAttribPointer(aColor, 3, GLES20.GL_FLOAT, false, STRIDE, vertices);
        indices.position(0);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, indices);
    }
}
