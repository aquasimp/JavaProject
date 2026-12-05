package com.xnacro.hazri.data.remote.dto;

import java.util.List;

/**
 * Course, roster, room, and timetable DTOs.
 */
public final class CourseRoomDtos {

    private CourseRoomDtos() {
    }

    public static class CourseResponse {
        public String id;
        public String code;
        public String name;
        public String term;
        public String batchLabel;
        public String ownerTeacherId;
        public String createdAt;
    }

    public static class CreateCourseRequest {
        public final String code;
        public final String name;
        public final String term;
        public final String batchLabel;

        public CreateCourseRequest(String code, String name, String term, String batchLabel) {
            this.code = code;
            this.name = name;
            this.term = term;
            this.batchLabel = batchLabel;
        }
    }

    public static class AddStudentRequest {
        public final String rollNo;
        public final String fullName;
        public final String email;

        public AddStudentRequest(String rollNo, String fullName, String email) {
            this.rollNo = rollNo;
            this.fullName = fullName;
            this.email = email;
        }
    }

    public static class AddStudentResponse {
        public String studentId;
        public String rollNo;
        public String fullName;
        public String email;
        public boolean alreadyActive;
        public String activationCode;
        public String activationExpiresAt;
    }

    public static class ImportRosterJsonRequest {
        public final String csv;

        public ImportRosterJsonRequest(String csv) {
            this.csv = csv;
        }
    }

    public static class RosterImportResponse {
        public int processedCount;
        public List<AddStudentResponse> students;
    }

    public static class RosterEntryResponse {
        public String id;
        public String rollNo;
        public String fullName;
        public String email;
        public boolean activated;
        public String activatedAt;
        public String activationExpiresAt;
    }

    public static class RoomResponse {
        public String id;
        public String name;
        public String building;
        public double centerLat;
        public double centerLng;
        public double radiusM;
        public String calibratedAt;
        public int wifiBaselineApCount;
    }

    public static class CreateRoomRequest {
        public final String name;
        public final String building;
        public final double centerLat;
        public final double centerLng;
        public final double radiusM;

        public CreateRoomRequest(String name, String building, double centerLat, double centerLng, double radiusM) {
            this.name = name;
            this.building = building;
            this.centerLat = centerLat;
            this.centerLng = centerLng;
            this.radiusM = radiusM;
        }
    }

    public static class CalibrationSample {
        public final double lat;
        public final double lng;
        public final double accuracyM;

        public CalibrationSample(double lat, double lng, double accuracyM) {
            this.lat = lat;
            this.lng = lng;
            this.accuracyM = accuracyM;
        }
    }

    public static class RawWifiScan {
        public final String bssid;
        public final int rssiDbm;

        public RawWifiScan(String bssid, int rssiDbm) {
            this.bssid = bssid;
            this.rssiDbm = rssiDbm;
        }
    }

    public static class CalibrateRoomRequest {
        public final List<CalibrationSample> locationSamples;
        public final List<RawWifiScan> wifiScans;
        public final Double radiusM;

        public CalibrateRoomRequest(List<CalibrationSample> locationSamples, List<RawWifiScan> wifiScans, Double radiusM) {
            this.locationSamples = locationSamples;
            this.wifiScans = wifiScans;
            this.radiusM = radiusM;
        }
    }

    public static class TimetableSlotResponse {
        public String id;
        public String courseId;
        public String courseCode;
        public String courseName;
        public String dayOfWeek;
        public String startTime;
        public String endTime;
        public String roomId;
        public String roomName;
    }

    public static class CreateTimetableSlotRequest {
        public final String dayOfWeek;
        public final String startTime;
        public final String endTime;
        public final String roomId;

        public CreateTimetableSlotRequest(String dayOfWeek, String startTime, String endTime, String roomId) {
            this.dayOfWeek = dayOfWeek;
            this.startTime = startTime;
            this.endTime = endTime;
            this.roomId = roomId;
        }
    }
}
