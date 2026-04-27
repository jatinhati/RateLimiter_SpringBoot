package com.ratelimiting.rate_limiting.Controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public")
public class TestController {
    @GetMapping("/hello")
    public String hello(){
        return "You are under rate limiting!";
    }

}
