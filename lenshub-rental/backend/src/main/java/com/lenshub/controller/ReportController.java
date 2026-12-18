package com.lenshub.controller;

import com.lenshub.service.RentalService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
  private final RentalService rentalService;

  public ReportController(RentalService rentalService) {
    this.rentalService = rentalService;
  }

  @GetMapping("/returns")
  public Map<String, Object> getReturnReport(
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    return rentalService.getReturnReport(from, to);
  }
}
