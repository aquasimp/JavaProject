package com.xnacro.hazri.server.room;

import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.common.IpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Classroom lookup, creation, and calibration endpoints.
 */
@RestController
@RequestMapping("/api/v1/rooms")
public class RoomController {

    private final RoomService roomService;

    public RoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public List<RoomDtos.RoomResponse> list() {
        return roomService.listRooms();
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public RoomDtos.RoomResponse create(
            @Valid @RequestBody RoomDtos.CreateRoomRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return roomService.createRoom(
                request,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @PostMapping("/{id}/calibrate")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public RoomDtos.RoomResponse calibrate(
            @PathVariable UUID id,
            @Valid @RequestBody RoomDtos.CalibrateRoomRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return roomService.calibrateRoom(
                id,
                request,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }
}
