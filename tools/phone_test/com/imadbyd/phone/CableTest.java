package com.imadbyd.phone;

import java.io.*;
import java.net.*;
import java.security.*;

/** The phone app's cable code itself, over a socket to a device's ADB instead of a USB cable. */
public class CableTest {
    public static void main(String[] a) throws Exception {
        Socket s = new Socket("127.0.0.1", Integer.parseInt(a[0]));
        DataInputStream in = new DataInputStream(s.getInputStream());
        Adb.Pipe pipe = new Adb.Pipe() {
            @Override public void write(byte[] b) throws IOException { s.getOutputStream().write(b); s.getOutputStream().flush(); }
            @Override public void read(byte[] b, int waitMs) throws IOException { s.setSoTimeout(waitMs); in.readFully(b); }
            @Override public void close() throws IOException { s.close(); }
        };
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        CarSetup setup = new CarSetup();
        try (Adb adb = Adb.connect(pipe, g.generateKeyPair(), "imad-byd@test", 90_000, () -> System.out.println("ASKING THE OWNER"))) {
            System.out.println("ALLOWED");
            setup.run(adb, false);
        } finally { System.out.println(setup.report); }
        System.out.println("RESULT settings=" + setup.settings + " logs=" + setup.logs + " climate=" + setup.climate + " done=" + setup.done());
    }
}
