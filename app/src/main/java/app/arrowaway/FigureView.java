package app.arrowaway;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Build;

import app.arrowaway.engine.Arrow;
import app.arrowaway.engine.Board;
import app.arrowaway.engine.SolidShape;

import java.util.Arrays;

/**
 * A solid with arrows drawn on its faces. Drag to turn it, pinch to zoom.
 *
 * <p>Space is a grid of unit blocks. Every face belongs to its block, and every bit of arrow to the
 * block of air it lies in, so painting the blocks from the farthest to the nearest hides exactly
 * what should be hidden. Everything goes into one mesh of coloured triangles.
 */
final class FigureView extends PuzzleView {
    private static final float CAMERA = 3.4f; // distance from the centre, in figure radii
    private static final float NEAR = 0.7f; // nothing closer than this share of the way is drawn

    // Sizes on a face, in cells.
    private static final float LINE = 0.115f; // half the thickness of an arrow
    private static final float HEAD = 0.29f; // half the width of a head
    private static final float HEAD_BACK = 0.1f;
    private static final float HEAD_REACH = 0.36f;
    private static final float EDGE = 0.045f;
    private static final int JOIN = 10; // corners of the disc that rounds a bend
    private static final int FLUSH = 60_000; // indices are 16 bits

    private final Paint paint = new Paint();
    private final int solidColor;
    private final int inkColor;
    private final int activeColor;
    private int tint;

    /** Rows are the screen's right, down and towards-the-viewer directions, in figure space. */
    private final float[] turn = new float[9];
    private final float[] eye = new float[3]; // the camera in figure space
    private final int[] eyeBlock = new int[3];
    private ValueAnimator turning;
    private SolidShape solid;
    private float radius; // of the figure, in cells
    private float scale; // pixels per cell at the centre, before zoom

    // The faces towards the viewer, farthest first, and the corners of each on the screen.
    private boolean facesStale = true;
    private int faces;
    private long[] faceOrder = new long[0];
    private float[] corners = new float[0];

    // What to paint in this frame: a face, or the bit of an arrow's track inside one block.
    private int items;
    private long[] itemOrder = new long[0];
    private int[] itemArrow = new int[0]; // Board.EMPTY for a face
    private int[] itemPlace = new int[0]; // the face, or which cell of the track

    private int vertices;
    private int indices;
    private float[] vertex = new float[4096];
    private int[] vertexColor = new int[2048];
    private short[] index = new short[8192];

    private final int[] shades = new int[6];
    private final int[] edges = new int[6];
    private final float[] outline = new float[2 * JOIN];
    private final float[] centre = new float[3]; // of the cell being painted
    private final float[] point = new float[2];
    private int facing;

    FigureView(Context context, Listener listener) {
        super(context, listener);
        solidColor = context.getColor(R.color.solid);
        inkColor = context.getColor(R.color.ink);
        activeColor = context.getColor(R.color.active);
        paint.setColor(Color.WHITE);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            // Before Android 10 the graphics chip can't draw meshes, so let the processor do it.
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }
    }

    /** Gives each figure its own tone. */
    void setTone(int number) {
        int color = number % colors.length;
        tint = color == 0 ? solidColor : mix(solidColor, colors[color], 0.2f);
    }

    @Override
    void onLayoutPuzzle() {
        solid = (SolidShape) board.shape;
        double farthest = 1;
        for (int c = 0; c < solid.cells; c++) {
            double x = Math.abs(solid.x(c) + 0.5 - solid.width / 2.0) + 0.5;
            double y = Math.abs(solid.y(c) + 0.5 - solid.height / 2.0) + 0.5;
            double z = Math.abs(solid.z(c) + 0.5 - solid.depth / 2.0) + 0.5;
            farthest = Math.max(farthest, Math.sqrt(x * x + y * y + z * z));
        }
        radius = (float) farthest;
        float room = Math.min(getWidth(), getHeight()) / 2f;
        // Fits the ball around the figure in the view, allowing for perspective.
        scale = 0.98f * room / radius * (float) Math.sqrt(1 - 1 / (CAMERA * CAMERA));
        if (faceOrder.length < solid.cells) {
            faceOrder = new long[solid.cells];
            corners = new float[solid.cells * 8];
        }
        facesStale = true;
    }

    /** Back to the starting view: slightly from above and from the side. */
    void resetTurn() {
        stopTurning();
        Arrays.fill(turn, 0f);
        turn[0] = turn[4] = turn[8] = 1f;
        rotate(-0.6f, 0.45f);
        invalidate();
    }

    @Override
    void onDrag(float dx, float dy) {
        stopTurning();
        float perPixel = 3.4f / Math.max(1, Math.min(getWidth(), getHeight())) / (float) Math.sqrt(zoom);
        rotate(dx * perPixel, dy * perPixel);
    }

    @Override
    void onZoom(float focusX, float focusY, float factor) {
        // The figure stays centred, and turning it brings any side to the middle.
        facesStale = true;
    }

    /** Hints at an arrow, turning the figure if its head is out of sight. */
    @Override
    void showHint(int id) {
        super.showHint(id);
        stopTurning();
        Arrow a = board.arrow(id);
        int head = a.cell(a.length() - 1);
        if (isInSight(head)) return;
        float[] start = turn.clone();
        float[] axis = new float[3];
        float angle = findTurn(head, start, axis);
        if (angle == 0f) {
            zoom = 1f; // zoomed in this far, it can't be brought onto the screen
            angle = findTurn(head, start, axis);
        }
        float full = angle;
        turnFrom(start, axis, 0f);
        turning = ValueAnimator.ofFloat(0f, 1f);
        turning.setDuration(500);
        turning.addUpdateListener(t -> {
            turnFrom(start, axis, full * (float) t.getAnimatedValue());
            invalidate();
        });
        turning.start();
    }

    private void stopTurning() {
        if (turning != null) turning.cancel();
        turning = null;
    }

    @Override
    protected void onDetachedFromWindow() {
        stopTurning();
        super.onDetachedFromWindow();
    }

    /** Whether a cell is on the screen, uncovered, and not seen from too sharp an angle. */
    private boolean isInSight(int c) {
        updateFaces();
        int n = solid.normal(c);
        float towards = turn[6] * SolidShape.dx(n) + turn[7] * SolidShape.dy(n) + turn[8] * SolidShape.dz(n);
        if (towards < 0.4f) return false;
        lookAt(c, 0, 0);
        project(firstSide(), 0, 0);
        return point[0] > 0 && point[1] > 0 && point[0] < getWidth() && point[1] < getHeight()
                && faceAt(point[0], point[1]) == c;
    }

    /**
     * Finds a turn that brings a cell into sight, trying to look at it from different sides in case
     * another part of the figure is in the way. Returns the angle, or 0 if there is none.
     */
    private float findTurn(int c, float[] start, float[] axis) {
        int n = solid.normal(c);
        float x = start[0] * SolidShape.dx(n) + start[1] * SolidShape.dy(n) + start[2] * SolidShape.dz(n);
        float y = start[3] * SolidShape.dx(n) + start[4] * SolidShape.dy(n) + start[5] * SolidShape.dz(n);
        float z = start[6] * SolidShape.dx(n) + start[7] * SolidShape.dy(n) + start[8] * SolidShape.dz(n);
        for (int i = 0; i < 24; i++) {
            // Where the face should look: almost at the viewer first, then more and more sideways.
            double tilt = 0.35 + 0.3 * (i / 8);
            double around = Math.PI / 4 * (i % 8) + 0.4;
            float toX = (float) (Math.sin(tilt) * Math.cos(around));
            float toY = (float) (Math.sin(tilt) * Math.sin(around));
            float toZ = (float) Math.cos(tilt);
            axis[0] = y * toZ - z * toY;
            axis[1] = z * toX - x * toZ;
            axis[2] = x * toY - y * toX;
            float length = (float) Math.sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]);
            if (length < 0.01f) continue;
            for (int k = 0; k < 3; k++) axis[k] /= length;
            float angle = (float) Math.atan2(length, x * toX + y * toY + z * toZ);
            turnFrom(start, axis, angle);
            if (isInSight(c)) return angle;
        }
        return 0f;
    }

    /** Sets the turn to a starting one, rotated around an axis on the screen. */
    private void turnFrom(float[] start, float[] axis, float angle) {
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        for (int i = 0; i < 3; i++) {
            float x = start[i];
            float y = start[3 + i];
            float z = start[6 + i];
            float along = (axis[0] * x + axis[1] * y + axis[2] * z) * (1 - cos);
            turn[i] = x * cos + (axis[1] * z - axis[2] * y) * sin + axis[0] * along;
            turn[3 + i] = y * cos + (axis[2] * x - axis[0] * z) * sin + axis[1] * along;
            turn[6 + i] = z * cos + (axis[0] * y - axis[1] * x) * sin + axis[2] * along;
        }
        facesStale = true;
    }

    /** Turns the figure as if rolling it under a finger: yaw follows x and pitch follows y. */
    private void rotate(float yaw, float pitch) {
        rotateRows(0, yaw);
        rotateRows(1, pitch);
        // Tiny rounding errors add up over a long drag, so square the axes up again.
        normalize(0);
        float dot = turn[0] * turn[3] + turn[1] * turn[4] + turn[2] * turn[5];
        for (int i = 0; i < 3; i++) turn[3 + i] -= dot * turn[i];
        normalize(3);
        turn[6] = turn[1] * turn[5] - turn[2] * turn[4];
        turn[7] = turn[2] * turn[3] - turn[0] * turn[5];
        turn[8] = turn[0] * turn[4] - turn[1] * turn[3];
        facesStale = true;
    }

    private void rotateRows(int row, float angle) {
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        for (int i = 0; i < 3; i++) {
            float a = turn[row * 3 + i];
            float b = turn[6 + i];
            turn[row * 3 + i] = a * cos + b * sin;
            turn[6 + i] = b * cos - a * sin;
        }
    }

    private void normalize(int at) {
        float length = (float) Math.sqrt(turn[at] * turn[at] + turn[at + 1] * turn[at + 1]
                + turn[at + 2] * turn[at + 2]);
        for (int i = 0; i < 3; i++) turn[at + i] /= length;
    }

    @Override
    float slideDistance(int id) {
        return board.arrow(id).length() + 1.3f * radius;
    }

    // ---- Which faces show, and in what order ----

    private void updateFaces() {
        if (!facesStale) return;
        facesStale = false;
        for (int i = 0; i < 3; i++) {
            eye[i] = turn[6 + i] * CAMERA * radius + size(i) / 2f;
            eyeBlock[i] = (int) Math.floor(eye[i]);
        }
        faces = 0;
        for (int c = 0; c < solid.cells; c++) {
            if (isTowardsViewer(c)) {
                faceOrder[faces++] = order(solid.x(c), solid.y(c), solid.z(c), c);
            }
        }
        Arrays.sort(faceOrder, 0, faces);
        for (int i = 0; i < faces; i++) {
            lookAt((int) (faceOrder[i] & 0xFFFFF), 0, 0);
            outline(firstSide(), -0.5f, 0.5f, 0.5f, 0.5f);
            System.arraycopy(outline, 0, corners, i * 8, 8);
        }
    }

    private int size(int axis) {
        return axis == 0 ? solid.width : axis == 1 ? solid.height : solid.depth;
    }

    private boolean isTowardsViewer(int c) {
        int n = solid.normal(c);
        float x = eye[0] - solid.x(c) - 0.5f;
        float y = eye[1] - solid.y(c) - 0.5f;
        float z = eye[2] - solid.z(c) - 0.5f;
        return x * SolidShape.dx(n) + y * SolidShape.dy(n) + z * SolidShape.dz(n) > 0.5f;
    }

    /**
     * Sorts blocks from far to near. Along any line of sight, each coordinate only moves away from
     * the camera's, so a block that is closer on one axis is never behind one that is farther.
     */
    private long order(int x, int y, int z, int item) {
        long order = 0x3FF - Math.min(0x3FF, Math.abs(z - eyeBlock[2]));
        order = order << 10 | 0x3FF - Math.min(0x3FF, Math.abs(y - eyeBlock[1]));
        order = order << 10 | 0x3FF - Math.min(0x3FF, Math.abs(x - eyeBlock[0]));
        return order << 20 | item;
    }

    // ---- Painting ----

    @Override
    protected void onDraw(Canvas canvas) {
        if (board == null || solid == null) return;
        updateFaces();
        for (int d = 0; d < 6; d++) {
            shades[d] = shade(d);
            edges[d] = mix(shades[d], inkColor, 0.3f);
        }
        items = 0;
        for (int i = 0; i < faces; i++) {
            int c = (int) (faceOrder[i] & 0xFFFFF);
            add(solid.x(c), solid.y(c), solid.z(c), Board.EMPTY, c);
        }
        for (int id = 0; id < board.arrowCount(); id++) {
            if (isShown(id)) addArrow(id);
        }
        Arrays.sort(itemOrder, 0, items);
        for (int i = 0; i < items; i++) {
            int item = (int) (itemOrder[i] & 0xFFFFF);
            if (itemArrow[item] == Board.EMPTY) {
                paintFace(itemPlace[item]);
            } else {
                paintTrack(itemArrow[item], itemPlace[item]);
            }
            if (vertices > FLUSH) flush(canvas);
        }
        flush(canvas);
    }

    private void add(int x, int y, int z, int arrow, int place) {
        if (items == itemOrder.length) {
            int more = Math.max(1024, items * 2);
            itemOrder = Arrays.copyOf(itemOrder, more);
            itemArrow = Arrays.copyOf(itemArrow, more);
            itemPlace = Arrays.copyOf(itemPlace, more);
        }
        itemOrder[items] = order(x, y, z, items);
        itemArrow[items] = arrow;
        itemPlace[items++] = place;
    }

    /** Splits an arrow, wherever it has slid to, into the bits that lie in each block of air. */
    private void addArrow(int id) {
        Arrow a = board.arrow(id);
        int last = a.length() - 1;
        float shift = shiftOf(id);
        float grow = swell(id);
        int from = Math.max(0, Math.round(shift - LINE * grow));
        int to = Math.round(last + shift + HEAD_REACH * grow);
        for (int j = from; j <= to; j++) {
            int c = a.cell(Math.min(j, last));
            if (shift == 0f && !isTowardsViewer(c)) continue; // hidden by its own block
            int past = Math.max(0, j - last);
            int n = solid.normal(c);
            add(solid.x(c) + past * SolidShape.dx(a.dir) + SolidShape.dx(n),
                    solid.y(c) + past * SolidShape.dy(a.dir) + SolidShape.dy(n),
                    solid.z(c) + past * SolidShape.dz(a.dir) + SolidShape.dz(n), id, j);
        }
    }

    private void paintFace(int c) {
        lookAt(c, 0, 0);
        int side = firstSide();
        outline(side, -0.5f, 0.5f, 0.5f, 0.5f);
        fill(4, shades[facing], 0);
        for (int k = 0; k < 4; k++) {
            int d = sideOf(side, k);
            if (solid.flatTowards(c, d)) continue;
            outline(d, 0.5f - EDGE, 0.5f, 0.5f, 0.5f);
            // Against the background, the outer side of the line needs softening as well.
            fill(4, edges[facing], isTowardsViewer(solid.step(c, d)) ? 1 : 1 | 4);
        }
    }

    /** The side of a face that edge k of its outline lies on; see outline(). */
    private int sideOf(int side, int k) {
        return k == 0 ? side ^ 1 : k == 2 ? side : k == 1 ? across(side) : across(side) ^ 1;
    }

    private void paintTrack(int id, int j) {
        Arrow a = board.arrow(id);
        int last = a.length() - 1;
        int k = Math.min(j, last);
        lookAt(a.cell(k), a.dir, j - k);
        if (depth() > NEAR * CAMERA * radius) return;
        float tail = shiftOf(id);
        float head = last + tail;
        float grow = swell(id);
        int color = inkColor;
        if (isBumping(id)) {
            color = blockedColor;
        } else if (isHinted(id)) {
            color = activeColor;
        } else if (board.isRemoved(id)) {
            float gone = tail / slideDistance(id);
            color = withAlpha(activeColor, Math.min(1f, 2.5f * (1 - gone)));
        }
        int out = a.exit(k);
        int in = j == 0 || j > last ? out ^ 1 : a.entry(k);
        if (in == (out ^ 1)) {
            paintStretch(out, 1, j, j - 0.5f, j + 0.5f, tail, head, grow, color);
        } else {
            paintStretch(in, -1, j, j - 0.5f, j, tail, head, grow, color);
            paintStretch(out, 1, j, j, j + 0.5f, tail, head, grow, color);
            if (tail <= j && j <= head) {
                for (int i = 0; i < JOIN; i++) {
                    double angle = 2 * Math.PI * i / JOIN;
                    project(out, LINE * grow * (float) Math.cos(angle),
                            LINE * grow * (float) Math.sin(angle));
                    outline[2 * i] = point[0];
                    outline[2 * i + 1] = point[1];
                }
                fill(JOIN, color, -1);
            }
        }
    }

    /**
     * The part of an arrow between two places on its track, which must be straight there. Side is
     * the way the track runs, seen from the middle of cell j; sign says if that is forwards.
     */
    private void paintStretch(int side, int sign, int j, float from, float to,
            float tail, float head, float grow, int color) {
        float line = LINE * grow;
        // A rounded tail, the body, and the head.
        paintPart(side, sign, j, from, to, tail - line, 0.4f * line, tail - 0.5f * line, 0.87f * line, color);
        paintPart(side, sign, j, from, to, tail - 0.5f * line, 0.87f * line, tail, line, color);
        paintPart(side, sign, j, from, to, tail, line, head, line, color);
        paintPart(side, sign, j, from, to,
                head - HEAD_BACK * grow, HEAD * grow, head + HEAD_REACH * grow, 0f, color);
    }

    private void paintPart(int side, int sign, int j, float from, float to,
            float start, float startWidth, float end, float endWidth, int color) {
        float a = Math.max(from, start);
        float b = Math.min(to, end);
        if (a >= b) return;
        float perCell = (endWidth - startWidth) / (end - start);
        outline(side, sign * (a - j), startWidth + (a - start) * perCell,
                sign * (b - j), startWidth + (b - start) * perCell);
        // Soften the long sides, and the back of a head or tail if it is in this stretch.
        fill(4, color, 2 | 8 | (a == start && startWidth != endWidth ? 1 : 0));
    }

    /** A four-sided outline on the current face: two ends across the given side's direction. */
    private void outline(int side, float at, float width, float at2, float width2) {
        project(side, at, -width);
        outline[0] = point[0];
        outline[1] = point[1];
        project(side, at, width);
        outline[2] = point[0];
        outline[3] = point[1];
        project(side, at2, width2);
        outline[4] = point[0];
        outline[5] = point[1];
        project(side, at2, -width2);
        outline[6] = point[0];
        outline[7] = point[1];
    }

    // ---- From a place on a face to a place on the screen ----

    /** Makes a cell current, or the place this many cells further on in its plane. */
    private void lookAt(int c, int direction, int past) {
        facing = solid.normal(c);
        centre[0] = solid.x(c) + 0.5f + 0.5f * SolidShape.dx(facing)
                + past * SolidShape.dx(direction) - solid.width / 2f;
        centre[1] = solid.y(c) + 0.5f + 0.5f * SolidShape.dy(facing)
                + past * SolidShape.dy(direction) - solid.height / 2f;
        centre[2] = solid.z(c) + 0.5f + 0.5f * SolidShape.dz(facing)
                + past * SolidShape.dz(direction) - solid.depth / 2f;
    }

    private float depth() {
        return turn[6] * centre[0] + turn[7] * centre[1] + turn[8] * centre[2];
    }

    /** Any direction along the current face. */
    private int firstSide() {
        return facing >> 1 == 0 ? 2 : 0;
    }

    /** The direction along the current face that is square to this one. Pairs are y, x, z. */
    private int across(int side) {
        return 2 * (3 - (side >> 1) - (facing >> 1));
    }

    /** Sets point to a place on the current face: so far to one side, and so far across it. */
    private void project(int side, float along, float across) {
        int other = across(side);
        float x = centre[0] + along * SolidShape.dx(side) + across * SolidShape.dx(other);
        float y = centre[1] + along * SolidShape.dy(side) + across * SolidShape.dy(other);
        float z = centre[2] + along * SolidShape.dz(side) + across * SolidShape.dz(other);
        float away = CAMERA * radius;
        float size = scale * zoom * away / (away - turn[6] * x - turn[7] * y - turn[8] * z);
        point[0] = getWidth() / 2f + size * (turn[0] * x + turn[1] * y + turn[2] * z);
        point[1] = getHeight() / 2f + size * (turn[3] * x + turn[4] * y + turn[5] * z);
    }

    // ---- The mesh ----

    /**
     * Adds the outline as a filled shape. For every edge whose bit is set in soft, a one pixel wide
     * strip outside it fades to nothing, which keeps slanted edges from looking jagged.
     */
    private void fill(int n, int color, int soft) {
        makeRoom(n * 5, n * 9);
        int first = vertices;
        float area = 0;
        for (int i = 0; i < n; i++) {
            int next = (i + 1) % n;
            area += outline[2 * i] * outline[2 * next + 1] - outline[2 * next] * outline[2 * i + 1];
            addVertex(outline[2 * i], outline[2 * i + 1], color);
        }
        for (int i = 2; i < n; i++) addTriangle(first, first + i - 1, first + i);
        for (int i = 0; i < n; i++) {
            if ((soft >> i & 1) == 0) continue;
            int next = (i + 1) % n;
            float x = outline[2 * next] - outline[2 * i];
            float y = outline[2 * next + 1] - outline[2 * i + 1];
            float length = (float) Math.sqrt(x * x + y * y);
            if (length < 0.01f) continue;
            float outX = (area > 0 ? y : -y) / length;
            float outY = (area > 0 ? -x : x) / length;
            int a = vertices;
            addVertex(outline[2 * i] + outX, outline[2 * i + 1] + outY, color & 0xFFFFFF);
            addVertex(outline[2 * next] + outX, outline[2 * next + 1] + outY, color & 0xFFFFFF);
            addTriangle(first + i, first + next, a);
            addTriangle(a, first + next, a + 1);
        }
    }

    private void makeRoom(int moreVertices, int moreIndices) {
        if ((vertices + moreVertices) * 2 > vertex.length) {
            vertex = Arrays.copyOf(vertex, vertex.length * 2);
            vertexColor = Arrays.copyOf(vertexColor, vertexColor.length * 2);
        }
        if (indices + moreIndices > index.length) index = Arrays.copyOf(index, index.length * 2);
    }

    private void addVertex(float x, float y, int color) {
        vertex[2 * vertices] = x;
        vertex[2 * vertices + 1] = y;
        vertexColor[vertices++] = color;
    }

    private void addTriangle(int a, int b, int c) {
        index[indices++] = (short) a;
        index[indices++] = (short) b;
        index[indices++] = (short) c;
    }

    private void flush(Canvas canvas) {
        if (indices > 0) {
            canvas.drawVertices(Canvas.VertexMode.TRIANGLES, 2 * vertices, vertex, 0, null, 0,
                    vertexColor, 0, index, 0, indices, paint);
        }
        vertices = 0;
        indices = 0;
    }

    // ---- Colours ----

    /** The colour of faces that look this way, with the light coming over the viewer's left shoulder. */
    private int shade(int d) {
        float x = SolidShape.dx(d);
        float y = SolidShape.dy(d);
        float z = SolidShape.dz(d);
        float light = -0.35f * (turn[0] * x + turn[1] * y + turn[2] * z)
                - 0.65f * (turn[3] * x + turn[4] * y + turn[5] * z)
                + 0.67f * (turn[6] * x + turn[7] * y + turn[8] * z);
        return mix(Color.BLACK, tint, Math.min(1f, 0.8f + 0.28f * Math.max(0f, light)));
    }

    /** This much of the second colour, and the rest of the first. */
    private static int mix(int first, int second, float share) {
        return Color.rgb(
                Math.round(Color.red(first) + (Color.red(second) - Color.red(first)) * share),
                Math.round(Color.green(first) + (Color.green(second) - Color.green(first)) * share),
                Math.round(Color.blue(first) + (Color.blue(second) - Color.blue(first)) * share));
    }

    private static int withAlpha(int color, float alpha) {
        return Math.round(255 * alpha) << 24 | color & 0xFFFFFF;
    }

    // ---- Touch ----

    /** The arrow on the face under the finger, or the closest one in sight within a cell of it. */
    @Override
    int arrowAt(float px, float py) {
        updateFaces();
        int top = faceAt(px, py);
        if (top >= 0 && board.arrowAt(top) != Board.EMPTY) return board.arrowAt(top);
        int best = Board.EMPTY;
        double limit = 0.95 * scale * zoom;
        for (int i = 0; i < faces; i++) {
            int c = (int) (faceOrder[i] & 0xFFFFF);
            if (board.arrowAt(c) == Board.EMPTY) continue;
            lookAt(c, 0, 0);
            project(firstSide(), 0, 0);
            double d = Math.hypot(point[0] - px, point[1] - py);
            if (d < limit && faceAt(point[0], point[1]) == c) {
                limit = d;
                best = board.arrowAt(c);
            }
        }
        return best;
    }

    /** The cell in sight at this point of the screen, or -1. */
    private int faceAt(float px, float py) {
        for (int i = faces - 1; i >= 0; i--) {
            if (contains(i * 8, px, py)) return (int) (faceOrder[i] & 0xFFFFF);
        }
        return -1;
    }

    private boolean contains(int at, float px, float py) {
        int left = 0;
        for (int k = 0; k < 4; k++) {
            int a = at + 2 * k;
            int b = at + 2 * ((k + 1) % 4);
            float side = (corners[b] - corners[a]) * (py - corners[a + 1])
                    - (corners[b + 1] - corners[a + 1]) * (px - corners[a]);
            if (side > 0) left++;
        }
        return left == 0 || left == 4;
    }
}
