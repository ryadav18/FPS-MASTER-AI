package com.fpsmaster.ai.shizuku

import android.os.Parcel
import android.os.Parcelable

/**
 * Parcelable result returned across the Shizuku UserService binder boundary.
 */
data class CommandResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val rejected: Boolean = false,
    val rejectionReason: String = ""
) : Parcelable {

    val isSuccess: Boolean get() = !rejected && exitCode == 0

    constructor(parcel: Parcel) : this(
        exitCode = parcel.readInt(),
        stdout = parcel.readString().orEmpty(),
        stderr = parcel.readString().orEmpty(),
        rejected = parcel.readInt() != 0,
        rejectionReason = parcel.readString().orEmpty()
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeInt(exitCode)
        parcel.writeString(stdout)
        parcel.writeString(stderr)
        parcel.writeInt(if (rejected) 1 else 0)
        parcel.writeString(rejectionReason)
    }

    override fun describeContents(): Int = 0

    companion object CREATOR : Parcelable.Creator<CommandResult> {
        override fun createFromParcel(parcel: Parcel): CommandResult = CommandResult(parcel)
        override fun newArray(size: Int): Array<CommandResult?> = arrayOfNulls(size)
    }
}
