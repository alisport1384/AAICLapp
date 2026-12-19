package com.aaicl.app;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;

public final class WorkspaceFilesTest {
    interface Checked { void run() throws Exception; }
    static void failExpected(Checked c) throws Exception { try { c.run(); throw new AssertionError("Expected failure"); } catch (IOException | IllegalArgumentException expected) { } }
    static void check(boolean v) { if (!v) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        File tmp = Files.createTempDirectory("aaicl-test").toFile();
        String a = UUID.randomUUID().toString(), b = UUID.randomUUID().toString();
        WorkspaceFiles first = new WorkspaceFiles(tmp,a), second = new WorkspaceFiles(tmp,b);
        byte[] v = "سلام".getBytes(StandardCharsets.UTF_8); first.write("one/two.txt",v);
        check(Arrays.equals(v, first.read("one/two.txt"))); check(first.list("").equals(Arrays.asList("one/")));
        failExpected(() -> second.read("one/two.txt"));
        first.write("one/two.txt",new byte[]{3,4}); check(Arrays.equals(new byte[]{3,4},first.read("one/two.txt")));
        for (String p : Arrays.asList("../outside", "/absolute", "one/../../outside", "one//x", "./x", "one\\x", ".aaicl-hidden")) {
            failExpected(() -> first.write(p,new byte[1])); failExpected(() -> first.read(p));
        }
        failExpected(() -> first.write("large",new byte[WorkspaceFiles.MAX_FILE_BYTES+1]));
        failExpected(() -> new WorkspaceFiles(tmp,"../bad"));
        File external=Files.createTempDirectory("aaicl-outside").toFile();
        File root=new File(new File(tmp,"workspace-files"),a);
        Files.createSymbolicLink(new File(root,"link").toPath(),external.toPath());
        failExpected(() -> first.write("link/escape",new byte[]{1}));
        check(!new File(external,"escape").exists());
        System.out.println("WorkspaceFilesTest: passed");
    }
}
