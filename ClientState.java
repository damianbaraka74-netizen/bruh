package com.example.arenashowdown.client;

import com.example.arenashowdown.net.ResultPacket;
import com.example.arenashowdown.net.StatePacket;

/** Client mirror of what the server last told us. Read-only for the UI; the server stays authoritative. */
public final class ClientState {
    public static StatePacket state = new StatePacket();
    public static ResultPacket result;

    private ClientState() {
    }
}
