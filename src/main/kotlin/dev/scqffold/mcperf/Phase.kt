package dev.scqffold.mcperf

/** The parts of a client frame. Each moment of a frame belongs to exactly one phase. */
enum class Phase(val label: String) {
    /** Handling server packets and tasks queued for the client thread, such as received chunks. */
    TASKS("packets"),
    TICK("game tick"),

    /** Working out what is visible, apart from [CHUNKS]. */
    PREPARE("prepare"),

    /** Sodium scheduling and uploading chunk meshes. Without Sodium, chunk work counts towards other phases. */
    CHUNKS("chunks"),
    RENDER("render"),

    /** Handing the frame to the graphics driver, which waits here if the GPU is behind. */
    PRESENT("present"),
    FPS_LIMIT("FPS limit"),
    OTHER("other"),
}
