package com.vsmapp;

import org.json.JSONException;
import org.json.JSONObject;

final class Voter {
    final long id;
    final String backendId;
    final String serialNo;
    final String name;
    final String fatherName;
    final String motherName;
    final String address;
    final String voterId;
    final String guardian;
    final String serial;
    final String area;

    Voter(String id, String serialNo, String name, String fatherName, String motherName, String address) {
        this.id = 0;
        this.backendId = id;
        this.serialNo = serialNo;
        this.name = name;
        this.fatherName = fatherName;
        this.motherName = motherName;
        this.address = address;
        this.voterId = "";
        this.guardian = fatherName;
        this.serial = serialNo;
        this.area = address;
    }

    Voter(long id, String name, String voterId, String guardian, String serial, String area) {
        this.id = id;
        this.backendId = "";
        this.serialNo = serial;
        this.name = name;
        this.fatherName = guardian;
        this.motherName = "";
        this.address = area;
        this.voterId = voterId;
        this.guardian = guardian;
        this.serial = serial;
        this.area = area;
    }

    JSONObject toJson() throws JSONException {
        JSONObject row = new JSONObject();
        row.put("serial_no", serialNo);
        row.put("voter_name", name);
        row.put("father_name", fatherName);
        row.put("mother_name", motherName);
        row.put("address", address);
        return row;
    }

    static Voter fromJson(JSONObject row) {
        return new Voter(
                row.opt("id") == null || row.isNull("id") ? "" : String.valueOf(row.opt("id")),
                row.optString("serial_no", ""),
                row.optString("voter_name", ""),
                row.optString("father_name", ""),
                row.optString("mother_name", ""),
                row.optString("address", ""));
    }
}
