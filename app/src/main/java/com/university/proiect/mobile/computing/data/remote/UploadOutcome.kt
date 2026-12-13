package com.university.proiect.mobile.computing.data.remote

/** What happened to an upload when the request itself worked. */
enum class UploadOutcome {
    /** The server now has this version. */
    SAVED,

    /**
     * The server already had a newer (or equally new) version and kept it: last write wins,
     * enforced by the keep_newer_version trigger. The caller should download the server copy.
     */
    SERVER_IS_NEWER,

    /** A delete for a row that was never uploaded: nothing to do on the server. */
    NOT_ON_SERVER
}
