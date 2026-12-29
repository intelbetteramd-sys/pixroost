package app.pixroost.desktop.video.win;

import java.io.IOException;
import java.lang.foreign.MemorySegment;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

public class WindowsInstallGuardTest {
    // The runner's shared temp can be admin-only. Inherit the profile user's explicit access instead.
    @Rule public final TemporaryFolder temporary = new TemporaryFolder(Path.of(System.getenv("LOCALAPPDATA")).toFile());

    @BeforeClass
    public static void windowsOnly() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"));
    }

    @Test
    public void acceptsProgramFilesRepeatedly() throws IOException {
        var root = Path.of(System.getenv("ProgramFiles"));
        for (int i = 0; i < 10; i++) assertTrue(WindowsInstallGuard.protectedEntry(root));
    }

    @Test
    public void rejectsUserWritableDirectoryAndFile() throws IOException {
        assertFalse(WindowsInstallGuard.protectedEntry(temporary.newFolder().toPath()));
        assertFalse(WindowsInstallGuard.protectedEntry(temporary.newFile().toPath()));
    }

    @Test
    public void rejectsCompatibilityJunctionWhenPresent() throws IOException {
        var junction = Path.of(System.getenv("ProgramData"), "Application Data");
        if (Files.exists(junction, LinkOption.NOFOLLOW_LINKS)
                && ((int) Files.getAttribute(junction, "dos:attributes", LinkOption.NOFOLLOW_LINKS) & 0x400) != 0) {
            assertFalse(WindowsInstallGuard.protectedEntry(junction));
        }
    }

    @Test
    public void rejectsEachMutationGrantedToUsersEvenWhenInherited() {
        var acl = usersAcl();
        acl.set(JAVA_BYTE, 9, (byte) 0x10); // INHERITED_ACE
        int[] rights = {2, 4, 0x10, 0x40, 0x100, 0x10000, 0x40000, 0x80000, 0x10000000, 0x40000000};
        for (int right : rights) {
            acl.set(JAVA_INT, 12, right);
            assertFalse(Integer.toHexString(right), WindowsInstallGuard.protectedAcl(acl));
        }
    }

    @Test
    public void distinguishesReadOnlyInheritOnlyAndDenyFromEffectiveGrants() {
        var acl = usersAcl();
        assertTrue(WindowsInstallGuard.protectedAcl(acl));
        acl.set(JAVA_INT, 12, 0x10000000);
        acl.set(JAVA_BYTE, 9, (byte) 0x0b); // inherit only
        assertTrue(WindowsInstallGuard.protectedAcl(acl));
        acl.set(JAVA_BYTE, 9, (byte) 0);
        acl.set(JAVA_BYTE, 8, (byte) 1); // deny
        assertTrue(WindowsInstallGuard.protectedAcl(acl));
        acl.set(JAVA_BYTE, 8, (byte) 9); // callback allow
        assertFalse(WindowsInstallGuard.protectedAcl(acl));
    }

    @Test
    public void distinguishesAdministratorsFromUsersByRid() {
        var acl = usersAcl();
        acl.set(JAVA_INT, 12, 0x1f01ff);
        assertFalse(WindowsInstallGuard.protectedAcl(acl));
        acl.set(JAVA_INT, 28, 544);
        assertTrue(WindowsInstallGuard.protectedAcl(acl));
    }

    private static MemorySegment usersAcl() {
        // Little-endian ACL with one ACCESS_ALLOWED_ACE for BUILTIN Users (S-1-5-32-545).
        return MemorySegment.ofArray(new int[] {
                0x00200002, 1, 0x00180000, 0x1200a9, 0x0201, 0x05000000, 32, 545
        });
    }
}
