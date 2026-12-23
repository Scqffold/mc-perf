package dev.scqffold.mcperf

/**
 * The parts of a client frame. Each moment of a frame belongs to exactly one phase.
 *
 * @property parent the phase this one is a step of, if any
 */
enum class Phase(val label: String, val parent: Phase? = null) {
    /** Handling server packets and tasks queued for the client thread, such as received chunks. */
    TASKS("packets"),
    TICK("game tick"),

    /** Working out what is visible, apart from [CHUNKS]. */
    PREPARE("prepare"),

    /** Sodium scheduling and uploading chunk meshes. Without Sodium, chunk work counts towards other phases. */
    CHUNKS("chunks"),

    /** Sodium no longer tracking buffers that the garbage collector found. See [BufferCleanup]. */
    CHUNK_OLD_BUFFERS("old buffers", CHUNKS),

    /** Adding and removing chunks as they enter and leave the loaded area. */
    CHUNK_LOADING("chunk loading", CHUNKS),
    CHUNK_FRAME_SETUP("frame setup", CHUNKS),

    /** Finding translucent blocks that need sorting again after the camera moved. */
    CHUNK_SORTING("sorting", CHUNKS),
    CHUNK_ANIMATIONS("animations", CHUNKS),

    /** Finding the chunk sections in view, including any wait for Sodium's culling thread. */
    CHUNK_CULLING("culling", CHUNKS),
    CHUNK_SCHEDULING("scheduling", CHUNKS),

    /** Waiting for worker threads to finish meshes that must appear this frame. */
    CHUNK_WAIT("waiting for builds", CHUNKS),
    CHUNK_RESULTS("build results", CHUNKS),
    CHUNK_UPLOAD("upload", CHUNKS),

    /** Regular upkeep of the GPU buffers: compacting them and removing empty regions. */
    CHUNK_CLEANUP("buffer cleanup", CHUNKS),

    /** Moving a region's meshes to another GPU buffer because they no longer fit. */
    CHUNK_BUFFER_MOVE("buffer move", CHUNKS),

    /** Getting a GPU buffer, which creates one if none can be reused. */
    CHUNK_BUFFER_CREATE("buffer creation", CHUNKS),
    RENDER("render"),

    /** Handing the frame to the graphics driver, which waits here if the GPU is behind. */
    PRESENT("present"),
    FPS_LIMIT("FPS limit"),
    OTHER("other"),
}
