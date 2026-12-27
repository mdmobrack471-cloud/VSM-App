package com.vsmapp;

final class Voter {
    final long id;
    final String name;
    final String voterId;
    final String guardian;
    final String serial;
    final String area;

    Voter(long id, String name, String voterId, String guardian, String serial, String area) {
        this.id = id;
        this.name = name;
        this.voterId = voterId;
        this.guardian = guardian;
        this.serial = serial;
        this.area = area;
    }
}
