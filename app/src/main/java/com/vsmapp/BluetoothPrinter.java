package com.vsmapp;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class BluetoothPrinter {
    private static final UUID SERIAL_PORT_PROFILE =
            UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private BluetoothPrinter() {}

    static List<BluetoothDevice> pairedPrinters() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        return adapter == null ? new ArrayList<>() : new ArrayList<>(adapter.getBondedDevices());
    }

    static void print(String address, String slip) throws IOException {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            throw new IOException("Bluetooth is not available or enabled.");
        }
        BluetoothDevice device = adapter.getRemoteDevice(address);
        BluetoothSocket socket = device.createRfcommSocketToServiceRecord(SERIAL_PORT_PROFILE);
        try {
            adapter.cancelDiscovery();
            socket.connect();
            try (OutputStream output = socket.getOutputStream()) {
                output.write(new byte[]{0x1B, 0x40});
                output.write(slip.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                output.write(new byte[]{'\n', '\n', '\n'});
                output.flush();
            }
        } finally {
            socket.close();
        }
    }
}
