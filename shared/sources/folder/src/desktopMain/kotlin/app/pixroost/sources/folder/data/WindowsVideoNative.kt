package app.pixroost.sources.folder.data

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemoryLayout.PathElement.groupElement
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.invoke.MethodHandle

internal object WindowsVideoNative {
    private val linker = Linker.nativeLinker()
    private val kernel = SymbolLookup.libraryLookup("Kernel32.dll", Arena.global())
    private val nt = SymbolLookup.libraryLookup("ntdll.dll", Arena.global())
    val stateLayout = Linker.Option.captureStateLayout()
    val errorOffset = stateLayout.byteOffset(groupElement("GetLastError"))
    val queryDevice = function("QueryDosDeviceW", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, JAVA_INT))
    val finalName = function(
        "GetFinalPathNameByHandleW",
        FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, JAVA_INT, JAVA_INT),
    )
    val fileType = function("GetFileType", FunctionDescriptor.of(JAVA_INT, ADDRESS))
    val fileSize = function("GetFileSizeEx", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS))
    val cancel = function("CancelIoEx", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS))
    val read = ioFunction("ReadFile", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, ADDRESS))
    val result = ioFunction("GetOverlappedResult", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS, JAVA_INT))
    val create = linker.downcallHandle(
        nt.find("NtCreateFile").orElseThrow(),
        FunctionDescriptor.of(
            JAVA_INT,
            ADDRESS,
            JAVA_INT,
            ADDRESS,
            ADDRESS,
            ADDRESS,
            JAVA_INT,
            JAVA_INT,
            JAVA_INT,
            JAVA_INT,
            ADDRESS,
            JAVA_INT,
        ),
    )
    val dosError = linker.downcallHandle(
        nt.find("RtlNtStatusToDosError").orElseThrow(),
        FunctionDescriptor.of(JAVA_INT, JAVA_INT),
    )

    private fun function(name: String, descriptor: FunctionDescriptor): MethodHandle =
        linker.downcallHandle(kernel.find(name).orElseThrow(), descriptor)

    private fun ioFunction(name: String, descriptor: FunctionDescriptor): MethodHandle = linker.downcallHandle(
        kernel.find(name).orElseThrow(),
        descriptor,
        Linker.Option.captureCallState("GetLastError"),
    )
}
