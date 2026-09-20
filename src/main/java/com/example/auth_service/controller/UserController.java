package com.example.auth_service.controller;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.example.auth_service.service.UserService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import com.example.auth_service.dto.AuthRequest;
import com.example.auth_service.dto.AuthResponse;
import com.example.auth_service.entity.User;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/auth")
public class UserController {
    
    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody AuthRequest request) {
        try {
            User user = userService.register(request.getUsername(), request.getPassword());
            return ResponseEntity.status(HttpStatus.CREATED).body(new AuthResponse(user.getUsername()));
        } catch (IllegalArgumentException e ) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody AuthRequest request, HttpServletRequest sRequest) {
        try {
            HttpSession session = sRequest.getSession(false);
            if(session != null){
                session.invalidate();
            }
            User user = userService.login(request.getUsername(), request.getPassword());
            HttpSession newSession = sRequest.getSession(true);
            newSession.setAttribute("username", user.getUsername());
            return ResponseEntity.status(HttpStatus.OK).body(new AuthResponse(user.getUsername()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(e.getMessage());
        }
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(HttpServletRequest sRequest) {
        try {
            HttpSession session = sRequest.getSession(false);
            if(session == null){
                throw new IllegalArgumentException("Unauthorized");
            }
            if(session.getAttribute("username") != null){
                return ResponseEntity.status(HttpStatus.OK).body(session.getAttribute("username"));
            }
            else{
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Not allowed");
            }
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(e.getMessage());
        }
    }

    @DeleteMapping("/logout")
    public ResponseEntity<?> logout(HttpServletRequest sRequest) {
        HttpSession session = sRequest.getSession(false);
        if(session == null){
            return ResponseEntity.status(HttpStatus.OK).body("Already logged out");
        }
        session.invalidate();
        return ResponseEntity.status(HttpStatus.OK).body("Logged out");
    }

}
