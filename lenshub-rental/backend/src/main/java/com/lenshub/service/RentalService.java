package com.lenshub.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.lenshub.dto.CreateRentalRequest;
import com.lenshub.exception.ApiException;
import com.lenshub.model.Device;
import com.lenshub.model.DeviceCategory;
import com.lenshub.model.Rental;
import com.lenshub.model.RentalExtension;
import com.lenshub.model.RentalStatus;
import com.lenshub.repository.DeviceRepository;
import com.lenshub.repository.RentalExtensionRepository;
import com.lenshub.repository.RentalRepository;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RentalService {
  public static final int MAX_RENTAL_DAYS = 14;
  public static final int MAX_EXTENSION_COUNT = 2;
  public static final int MAX_ADDED_DAYS = 7;
  public static final int FULL_PRICE_ADDED_DAYS = 3;
  private static final List<RentalStatus> ACTIVE_STATUSES = List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP);

  private final RentalRepository rentalRepository;
  private final DeviceRepository deviceRepository;
  private final RentalExtensionRepository rentalExtensionRepository;
  private final String configuredToday;

  public RentalService(
      RentalRepository rentalRepository,
      DeviceRepository deviceRepository,
      RentalExtensionRepository rentalExtensionRepository,
      @Value("${lenshub.today:2026-12-21}") String configuredToday) {
    this.rentalRepository = rentalRepository;
    this.deviceRepository = deviceRepository;
    this.rentalExtensionRepository = rentalExtensionRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  /** Both periods include their first and last day. */
  public static boolean periodsOverlap(LocalDate startA, LocalDate endA, LocalDate startB, LocalDate endB) {
    return !startA.isAfter(endB) && !startB.isAfter(endA);
  }

  public List<Device> listDevices() {
    return deviceRepository.findAllByOrderByIdAsc();
  }

  public List<Rental> listRentals(String statusFilter, String categoryFilter, String dateFilter) {
    RentalStatus status = null;
    if (statusFilter != null && !statusFilter.isEmpty()) {
      try {
        status = RentalStatus.valueOf(statusFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }
    DeviceCategory category = null;
    if (categoryFilter != null && !categoryFilter.isEmpty()) {
      try {
        category = DeviceCategory.valueOf(categoryFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid category filter");
      }
    }
    LocalDate targetDate = null;
    if (dateFilter != null && !dateFilter.isEmpty()) {
      targetDate = parseStrictDate(dateFilter, "date");
    }

    List<Rental> rentals = rentalRepository.findAllByOrderByIdAsc();
    if (status != null) {
      final RentalStatus targetStatus = status;
      rentals = rentals.stream().filter(r -> r.getStatus() == targetStatus).toList();
    }
    if (category != null) {
      final DeviceCategory targetCategory = category;
      rentals = rentals.stream().filter(r -> r.getDevice().getCategory() == targetCategory).toList();
    }
    if (targetDate != null) {
      final LocalDate filterDate = targetDate;
      rentals = rentals.stream()
          .filter(r -> !r.getStartDate().isAfter(filterDate) && !r.getEndDate().isBefore(filterDate))
          .toList();
    }
    return rentals;
  }

  private Rental findRental(Long rentalId) {
    return rentalRepository.findById(rentalId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rental not found"));
  }

  public Map<String, Object> getRentalDetail(Long rentalId) {
    Rental rental = findRental(rentalId);
    List<RentalExtension> history = rentalExtensionRepository.findByRentalIdOrderByIdAsc(rentalId);
    return Map.of("rental", rental, "history", history);
  }

  private boolean hasConflict(Long deviceId, Long ignoredRentalId, LocalDate start, LocalDate end) {
    return rentalRepository.findByDeviceIdAndStatusIn(deviceId, ACTIVE_STATUSES).stream()
        .filter(other -> !other.getId().equals(ignoredRentalId))
        .anyMatch(other -> periodsOverlap(start, end, other.getStartDate(), other.getEndDate()));
  }

  public Rental createRental(CreateRentalRequest request) {
    if (request == null || request.getCustomerName() == null || request.getCustomerName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "customerName is required");
    }
    if (request.getDeviceId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "deviceId is required");
    }
    Device device = deviceRepository.findById(request.getDeviceId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Device not found"));
    LocalDate startDate = parseStrictDate(request.getStartDate(), "startDate");
    LocalDate endDate = parseStrictDate(request.getEndDate(), "endDate");
    if (startDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "startDate cannot be in the past");
    }
    if (endDate.isBefore(startDate)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "endDate cannot be before startDate");
    }
    long days = ChronoUnit.DAYS.between(startDate, endDate) + 1;
    if (days > MAX_RENTAL_DAYS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "A rental lasts at most 14 days");
    }
    if (hasConflict(device.getId(), -1L, startDate, endDate)) {
      throw new ApiException(HttpStatus.CONFLICT, "Device is already rented in this period");
    }

    Rental rental = new Rental();
    rental.setDevice(device);
    rental.setCustomerName(request.getCustomerName().trim());
    rental.setStartDate(startDate);
    rental.setEndDate(endDate);
    rental.setRentalFee((int) days * device.getDailyRate());
    rental.setDeposit(device.getDeposit());
    rental.setStatus(RentalStatus.RESERVED);
    return rentalRepository.save(rental);
  }

  public Rental pickUpRental(Long rentalId) {
    Rental rental = findRental(rentalId);
    if (rental.getStatus() != RentalStatus.RESERVED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only RESERVED rentals can be picked up");
    }
    LocalDate today = getToday();
    if (today.isBefore(rental.getStartDate()) || today.isAfter(rental.getEndDate())) {
      throw new ApiException(HttpStatus.CONFLICT, "Pick-up is only allowed during the rental period");
    }
    rental.setStatus(RentalStatus.PICKED_UP);
    return rentalRepository.save(rental);
  }

  @Transactional
  public Map<String, Object> extendRental(Long rentalId, String rawNewEndDate) {
    Rental rental = findRental(rentalId);
    if (rental.getStatus() != RentalStatus.RESERVED && rental.getStatus() != RentalStatus.PICKED_UP) {
      throw new ApiException(HttpStatus.CONFLICT, "Only RESERVED or PICKED_UP rentals can be extended");
    }

    LocalDate newEndDate = parseStrictDate(rawNewEndDate, "newEndDate");
    LocalDate oldEndDate = rental.getEndDate();
    if (!newEndDate.isAfter(oldEndDate)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newEndDate must be after the current endDate");
    }

    int addedDays = (int) ChronoUnit.DAYS.between(oldEndDate, newEndDate);
    if (addedDays > MAX_ADDED_DAYS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "One extension adds at most 7 days");
    }

    LocalDate today = getToday();
    if (oldEndDate.isBefore(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Overdue rental cannot be extended");
    }
    if (rental.getExtensionCount() >= MAX_EXTENSION_COUNT) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum extension limit (2) reached");
    }
    if (hasConflict(rental.getDevice().getId(), rental.getId(), oldEndDate.plusDays(1), newEndDate)) {
      throw new ApiException(HttpStatus.CONFLICT, "Device is already rented in the extended period");
    }

    int dailyRate = rental.getDevice().getDailyRate();
    int fullPriceDays = Math.min(addedDays, FULL_PRICE_ADDED_DAYS);
    int discountedDays = Math.max(0, addedDays - FULL_PRICE_ADDED_DAYS);
    int fee = fullPriceDays * dailyRate + (int) Math.round(discountedDays * dailyRate * 0.8);

    rental.setEndDate(newEndDate);
    rental.setExtensionCount(rental.getExtensionCount() + 1);
    rental.setExtensionFee(rental.getExtensionFee() + fee);
    Rental saved = rentalRepository.save(rental);

    RentalExtension log = new RentalExtension();
    log.setRentalId(rentalId);
    log.setOldEndDate(oldEndDate);
    log.setNewEndDate(newEndDate);
    log.setAddedDays(addedDays);
    log.setFee(fee);
    log.setCreatedAt(today);
    rentalExtensionRepository.save(log);

    List<RentalExtension> history = rentalExtensionRepository.findByRentalIdOrderByIdAsc(rentalId);
    return Map.of("rental", saved, "fee", fee, "history", history);
  }

  private int parseDamageFee(JsonNode body) {
    if (body == null || body.isMissingNode()) {
      return 0;
    }
    if (!body.isObject()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Request body must be a JSON object");
    }
    if (!body.has("damageFee")) {
      return 0;
    }
    JsonNode node = body.get("damageFee");
    if (node == null || !node.isIntegralNumber() || !node.canConvertToInt()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "damageFee must be a non-negative integer");
    }
    int damageFee = node.asInt();
    if (damageFee < 0) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "damageFee must be a non-negative integer");
    }
    return damageFee;
  }

  @Transactional
  public Rental returnRental(Long rentalId, JsonNode body) {
    Rental rental = findRental(rentalId);
    if (rental.getStatus() != RentalStatus.PICKED_UP) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PICKED_UP rentals can be returned");
    }
    int damageFee = parseDamageFee(body);

    LocalDate today = getToday();
    long lateDays = Math.max(0L, ChronoUnit.DAYS.between(rental.getEndDate(), today));
    int lateFee = 0;
    if (lateDays > 0) {
      int dailyRate = rental.getDevice().getDailyRate();
      long firstTwoDays = Math.min(lateDays, 2L);
      long remainingDays = Math.max(0L, lateDays - 2L);
      long rawLateFee = Math.round(firstTwoDays * dailyRate * 0.5) + remainingDays * dailyRate;
      lateFee = (int) Math.min(rawLateFee, rental.getDeposit());
    }

    long totalDue = (long) lateFee + damageFee;
    int refundAmount = (int) Math.max(0L, (long) rental.getDeposit() - totalDue);
    int extraCharge = (int) Math.max(0L, totalDue - (long) rental.getDeposit());

    rental.setLateFee(lateFee);
    rental.setDamageFee(damageFee);
    rental.setRefundAmount(refundAmount);
    rental.setExtraCharge(extraCharge);
    rental.setStatus(RentalStatus.RETURNED);
    rental.setReturnedDate(today);
    return rentalRepository.save(rental);
  }

  public Map<String, Object> getReturnReport(String rawFrom, String rawTo) {
    LocalDate from = parseStrictDate(rawFrom, "from");
    LocalDate to = parseStrictDate(rawTo, "to");
    if (from.isAfter(to)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "from must not be after to");
    }

    List<Rental> returnedRentals = rentalRepository.findAllByOrderByIdAsc().stream()
        .filter(r -> r.getStatus() == RentalStatus.RETURNED)
        .filter(r -> r.getReturnedDate() != null
            && !r.getReturnedDate().isBefore(from)
            && !r.getReturnedDate().isAfter(to))
        .toList();

    int returnedCount = returnedRentals.size();
    int lateCount = (int) returnedRentals.stream()
        .filter(r -> r.getReturnedDate().isAfter(r.getEndDate()))
        .count();
    int lateRate = returnedCount == 0
        ? 0
        : (int) Math.round(lateCount * 100.0 / returnedCount);
    long revenue = returnedRentals.stream()
        .mapToLong(r -> (long) r.getRentalFee() + r.getExtensionFee() + r.getLateFee() + r.getDamageFee())
        .sum();

    return Map.of(
        "from", from.toString(),
        "to", to.toString(),
        "returnedCount", returnedCount,
        "lateCount", lateCount,
        "lateRate", lateRate,
        "revenue", revenue);
  }
}
