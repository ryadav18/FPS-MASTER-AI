package com.fpsmaster.ai.shizuku;

import com.fpsmaster.ai.shizuku.CommandResult;

interface IShellUserService {
    /** Official Shizuku UserService destroy transaction code (16777114 in AIDL = 16777115 wire). */
    void destroy() = 16777114;

    /** Runs an allowlisted command directly via ProcessBuilder (no shell injection). */
    CommandResult execCommand(in String[] args, long timeoutMs) = 1;

    /** Returns UID of the privileged UserService process (typically 2000 for shell/ADB, 0 for root). */
    int getProcessUid() = 2;

    /** Returns a human-readable privilege identity summary. */
    String getIdentityInfo() = 3;

    /** Health check confirming the UserService binder is alive. */
    boolean ping() = 4;
}
