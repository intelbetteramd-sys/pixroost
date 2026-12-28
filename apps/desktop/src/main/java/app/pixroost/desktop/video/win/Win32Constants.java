package app.pixroost.desktop.video.win;

final class Win32Constants {
    private Win32Constants() {}

    // Windows SDK x64 sizes and byte offsets. DWORD is 32 bits even on Win64.
    static final int POINTER = 8;
    static final int EXTENDED_LIMIT_SIZE = 144;
    static final int LIMIT_FLAGS = 16;
    static final int ACTIVE_PROCESS_LIMIT = 40;
    static final int JOB_OBJECT_EXTENDED_LIMIT_INFORMATION = 9;
    static final int JOB_OBJECT_LIMIT_ACTIVE_PROCESS = 0x8;
    static final int JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE = 0x2000;

    static final int SID_AND_ATTRIBUTES_SIZE = 16;
    static final int SECURITY_CAPABILITIES_SIZE = 24;
    static final int CAPABILITY_COUNT = 16;
    static final int SE_GROUP_ENABLED = 4;
    static final int ATTRIBUTE_COUNT = 4;
    static final long SECURITY_CAPABILITIES = 0x20009L;
    static final long ALL_APPLICATION_PACKAGES_POLICY = 0x2000FL;
    static final long HANDLE_LIST = 0x20002L;
    static final long JOB_LIST = 0x2000DL;
    static final int ALL_APPLICATION_PACKAGES_OPT_OUT = 1;

    static final int STARTUP_INFO_EX_SIZE = 112;
    static final int STARTUP_FLAGS = 60;
    static final int STARTUP_STDIN = 80;
    static final int STARTUP_ATTRIBUTES = 104;
    static final int PROCESS_INFORMATION_SIZE = 24;
    static final int STARTF_USESTDHANDLES = 0x100;
    static final int CREATE_SUSPENDED = 0x4;
    static final int CREATE_UNICODE_ENVIRONMENT = 0x400;
    static final int EXTENDED_STARTUPINFO_PRESENT = 0x80000;
    static final int CREATE_NO_WINDOW = 0x08000000;
    static final int HANDLE_FLAG_INHERIT = 1;
    static final int WAIT_TIMEOUT = 258;
    static final int EXIT_TIMEOUT_MS = 5000;
    static final int ERROR_BROKEN_PIPE = 109;
    static final int ERROR_INSUFFICIENT_BUFFER = 122;
    static final int TRANSFER_SIZE = 65536;
    static final int MAX_COMMAND_CHARS = 32767;
    static final int SYSTEM_PATH_CHARS = 260;
}
