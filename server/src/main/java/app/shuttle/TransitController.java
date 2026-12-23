package app.shuttle;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@RestController
@RequestMapping("/api")
class TransitController {
    record IncidentRequest(@NotBlank @Size(max=36) String tripId, @NotBlank @Size(max=30) String category,
                           @NotBlank @Size(max=100) String requestKey) {}
    record RouteRequest(@NotBlank @Size(max=100) String name, @NotBlank String originId, @NotBlank String destinationId) {}
    record VehicleRequest(@NotBlank @Size(max=80) String name, @Min(1) @Max(100) int capacity) {}
    record CalendarRequest(@NotBlank @Size(max=100) String name, @NotBlank @Size(max=80) String zone,
                           @NotBlank @Size(max=10) String startDate, @NotBlank @Size(max=10) String endDate, @Min(0) @Max(127) int weekdayMask) {}
    record ExceptionRequest(@NotBlank @Size(max=10) String date, boolean enabled) {}
    record TemplateRequest(@NotBlank String routeId, @NotBlank String vehicleId, @NotBlank String calendarId,
                           @NotBlank @Size(max=5) String localDeparture, @Min(60) @Max(86400) int durationSeconds) {}
    record ImportPreviewRequest(@NotBlank @Size(max=131072) String csv) {}
    record ImportConfirmRequest(@NotBlank @Size(max=131072) String csv, @NotBlank @Size(max=64) String digest) {}
    record PublishRequest(@NotBlank @Size(max=10) String date) {}
    record FootpathRequest(@NotBlank String originId, @NotBlank String destinationId, @Min(1) @Max(86400) int seconds) {}
    record AccountRequest(@NotBlank @Size(max=80) String username, @NotBlank @Size(max=72) String password,
                          @NotBlank @Size(max=20) String role) {}
    record PasswordResetRequest(@NotBlank @Size(max=72) String password) {}
    record LoginRequest(@NotBlank @Size(max=80) String username, @NotBlank @Size(max=128) String password) {}
    record BookingRequest(@NotBlank @Size(max=36) String tripId, @Min(1) @Max(100) int seat,
                          @NotBlank @Size(max=100) String requestKey) {}
    record DraftRequest(@jakarta.validation.constraints.NotEmpty @Size(max=16)
                        List<@NotBlank @Size(max=36) String> tripIds) {}
    record ConfirmLegRequest(@NotBlank @Size(max=36) String tripId, @Min(1) @Max(100) int seat) {}
    record AliasRequest(@NotBlank @jakarta.validation.constraints.Pattern(regexp="en|zh-CN|ja") String language,
                        @NotBlank @Size(max=100) String alias) {}
    record StopRequest(@NotBlank @Size(max=100) String name, Double latitude, Double longitude) {}
    record TripRequest(@NotBlank @Size(max=36) String originId, @NotBlank @Size(max=36) String destinationId,
                       long departure, long arrival, @Min(1) @Max(100) int capacity, @NotBlank @Size(max=80) String vehicle) {}
    record BoardRequest(@NotBlank @Size(max=36) String tripId, @NotBlank @Size(max=100) String code) {}
    record NoticeRequest(@NotBlank @Size(max=500) String body) {}
    record GrantRequest(@NotBlank @Size(max=80) String observerName, long expiresAt) {}
    record DelayRequest(@Min(0) @Max(3600) int seconds, Double progress) {}
    record TripCancelRequest(@NotBlank @Size(max=300) String reason,
        @jakarta.validation.constraints.Pattern(regexp="VEHICLE|WEATHER|OPERATIONS|OTHER") String category) {}
    record RerouteRequest(@NotBlank @Size(max=36) String destinationId, long arrival) {}
    record AssignmentRequest(@NotBlank @Size(max=36) String inspectorId, @NotBlank @Size(max=36) String tripId) {}

    private final RebookingService rebooking;
    private final ClientAddress clientAddress;
    private final StopNames stopNames;
    private final ScheduleImport imports;
    private final IncidentService incidents;
    private final OperationsInsights insights;
    private final ServicePlanning planning;
    private final AccountService accounts;
    private final AuthService auth;
    private final TransitService transit;
    private final JourneyPlanner planner;
    private final AssistantService assistant;

    TransitController(AuthService auth, TransitService transit, JourneyPlanner planner, AssistantService assistant, AccountService accounts, ServicePlanning planning, OperationsInsights insights, IncidentService incidents, ScheduleImport imports, StopNames stopNames, ClientAddress clientAddress, RebookingService rebooking) {
        this.rebooking = rebooking;
        this.clientAddress = clientAddress;
        this.stopNames = stopNames;
        this.imports = imports;
        this.incidents = incidents;
        this.insights = insights;
        this.planning = planning;
        this.accounts = accounts;
        this.auth = auth;
        this.transit = transit;
        this.planner = planner;
        this.assistant = assistant;
    }

    @GetMapping("/health")
    Object health() { return java.util.Map.of("status", "ok"); }

    @PostMapping("/login")
    AuthService.Login login(@Valid @RequestBody LoginRequest input, HttpServletRequest request) {
        return auth.login(input.username(), input.password(), clientAddress.resolve(request));
    }

    @PostMapping("/logout")
    void logout(@RequestHeader(HttpHeaders.AUTHORIZATION) String header) {
        if (header.startsWith("Bearer ")) auth.logout(header.substring(7));
    }

    @GetMapping("/me")
    AuthService.Account me(@AuthenticationPrincipal AuthService.Account account) { return account; }

    @GetMapping("/incidents") @PreAuthorize("hasAnyRole('PASSENGER','DISPATCHER')")
    List<IncidentService.Incident> incidents(@AuthenticationPrincipal AuthService.Account a) {
        return a.role().equals("DISPATCHER") ? incidents.all() : incidents.mine(a.id());
    }
    @PostMapping("/incidents") @PreAuthorize("hasRole('PASSENGER')")
    IncidentService.Incident report(@AuthenticationPrincipal AuthService.Account a, @Valid @RequestBody IncidentRequest r) {
        return incidents.report(a.id(),r.tripId(),r.category(),r.requestKey());
    }
    @PostMapping("/incidents/{id}/acknowledge") @PreAuthorize("hasRole('DISPATCHER')")
    void acknowledge(@AuthenticationPrincipal AuthService.Account a, @PathVariable String id) { incidents.acknowledge(id,a.id()); }

    @GetMapping("/insights/capacity") @PreAuthorize("hasRole('DISPATCHER')")
    List<OperationsInsights.CapacitySignal> capacity() { return insights.capacity(); }
    @PostMapping("/insights/disruption-preview") @PreAuthorize("hasRole('DISPATCHER')")
    OperationsInsights.Preview preview(@RequestBody OperationsInsights.PreviewRequest request) {
        return insights.preview(request);
    }

    @GetMapping("/routes") @PreAuthorize("hasRole('DISPATCHER')")
    List<ServicePlanning.Route> routes() { return planning.routes(); }
    @PostMapping("/routes") @PreAuthorize("hasRole('DISPATCHER')")
    ServicePlanning.Route route(@AuthenticationPrincipal AuthService.Account a, @Valid @RequestBody RouteRequest r) {
        return planning.route(r.name(), r.originId(), r.destinationId(), a.id());
    }
    @GetMapping("/vehicles") @PreAuthorize("hasRole('DISPATCHER')")
    List<ServicePlanning.Vehicle> vehicles() { return planning.vehicles(); }
    @PostMapping("/vehicles") @PreAuthorize("hasRole('DISPATCHER')")
    ServicePlanning.Vehicle vehicle(@AuthenticationPrincipal AuthService.Account a, @Valid @RequestBody VehicleRequest r) {
        return planning.vehicle(r.name(), r.capacity(), a.id());
    }
    @GetMapping("/calendars") @PreAuthorize("hasRole('DISPATCHER')")
    List<ServicePlanning.Calendar> calendars() { return planning.calendars(); }
    @PostMapping("/calendars") @PreAuthorize("hasRole('DISPATCHER')")
    ServicePlanning.Calendar calendar(@AuthenticationPrincipal AuthService.Account a, @Valid @RequestBody CalendarRequest r) {
        return planning.calendar(r.name(),r.zone(),r.startDate(),r.endDate(),r.weekdayMask(),a.id());
    }
    @PostMapping("/calendars/{id}/exceptions") @PreAuthorize("hasRole('DISPATCHER')")
    void exception(@AuthenticationPrincipal AuthService.Account a, @PathVariable String id, @Valid @RequestBody ExceptionRequest r) {
        planning.exception(id,r.date(),r.enabled(),a.id());
    }
    @GetMapping("/templates") @PreAuthorize("hasRole('DISPATCHER')")
    List<ServicePlanning.Template> templates() { return planning.templates(); }
    @PostMapping("/templates") @PreAuthorize("hasRole('DISPATCHER')")
    ServicePlanning.Template template(@AuthenticationPrincipal AuthService.Account a, @Valid @RequestBody TemplateRequest r) {
        return planning.template(r.routeId(),r.vehicleId(),r.calendarId(),r.localDeparture(),r.durationSeconds(),a.id());
    }
    @PostMapping("/templates/{id}/publish") @PreAuthorize("hasRole('DISPATCHER')")
    Object publish(@AuthenticationPrincipal AuthService.Account a, @PathVariable String id, @Valid @RequestBody PublishRequest r) {
        return java.util.Map.of("published",planning.publish(id,r.date(),a.id()));
    }
    @PostMapping("/schedule-import/preview") @PreAuthorize("hasRole('DISPATCHER')")
    ScheduleImport.Preview previewImport(@Valid @RequestBody ImportPreviewRequest r) { return imports.preview(r.csv()); }

    @PostMapping("/schedule-import/confirm") @PreAuthorize("hasRole('DISPATCHER')")
    ScheduleImport.Result confirmImport(@AuthenticationPrincipal AuthService.Account a, @Valid @RequestBody ImportConfirmRequest r) {
        return imports.confirm(r.csv(), r.digest(), a.id());
    }

    @PostMapping("/footpaths") @PreAuthorize("hasRole('DISPATCHER')")
    void footpath(@AuthenticationPrincipal AuthService.Account a, @Valid @RequestBody FootpathRequest r) {
        planning.footpath(r.originId(),r.destinationId(),r.seconds(),a.id());
    }

    @PostMapping("/accounts")
    @PreAuthorize("hasRole('DISPATCHER')")
    AuthService.Account createAccount(@AuthenticationPrincipal AuthService.Account actor, @Valid @RequestBody AccountRequest input) {
        return accounts.create(input.username(), input.password(), input.role(), actor.id());
    }

    @GetMapping("/accounts") @PreAuthorize("hasRole('DISPATCHER')")
    List<AccountService.AccountState> accountList() { return accounts.list(); }

    @PostMapping("/accounts/{id}/disable") @PreAuthorize("hasRole('DISPATCHER')")
    void disableAccount(@AuthenticationPrincipal AuthService.Account actor, @PathVariable String id) {
        accounts.disable(id, actor.id());
    }

    @PostMapping("/accounts/{id}/reset-password") @PreAuthorize("hasRole('DISPATCHER')")
    void resetPassword(@AuthenticationPrincipal AuthService.Account actor, @PathVariable String id,
                       @Valid @RequestBody PasswordResetRequest input) {
        accounts.resetPassword(id, input.password(), actor.id());
    }

    @GetMapping("/inspectors")
    @PreAuthorize("hasRole('DISPATCHER')")
    List<AuthService.Account> inspectors() { return accounts.inspectors(); }

    @GetMapping("/grants")
    @PreAuthorize("hasRole('PASSENGER')")
    List<TransitService.Grant> grants(@AuthenticationPrincipal AuthService.Account account) { return transit.grants(account.id()); }

    @GetMapping("/trips/{id}/status")
    TransitService.TripStatus status(@AuthenticationPrincipal AuthService.Account account, @PathVariable String id) {
        return transit.status(id, account);
    }

    @GetMapping("/stops")
    List<TransitService.Stop> stops() { return transit.stops(); }

    @GetMapping("/trips")
    List<TransitService.Trip> trips(@RequestParam long from) {
        if (from < 0 || from > 4102444800L) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return transit.trips(from, from + 172800);
    }

    @GetMapping("/trips/page")
    TransitService.TripPage tripPage(@RequestParam long from, @RequestParam(required=false) Long afterDeparture,
            @RequestParam(required=false) String afterId, @RequestParam(defaultValue="100") int limit) {
        if (from < 0 || from > 4102444800L || limit < 1 || limit > 200 ||
            (afterDeparture == null) != (afterId == null) ||
            (afterId != null && (afterId.isBlank() || afterId.length() > 36 ||
                afterDeparture < from || afterDeparture > from+172800)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return transit.tripPage(from,afterDeparture,afterId,limit);
    }

    @GetMapping("/journeys")
    JourneyPlanner.Journey journey(@RequestParam String origin, @RequestParam String destination, @RequestParam long departure) {
        if (departure < 0 || departure > 4102444800L) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return planner.plan(origin, destination, departure);
    }

    @GetMapping("/journeys/options")
    List<JourneyPlanner.JourneyOption> journeyOptions(@RequestParam String origin, @RequestParam String destination,
                                                     @RequestParam long departure) {
        if (departure < 0 || departure > 4102444800L) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return planner.options(origin, destination, departure);
    }

    @PostMapping("/bookings")
    @PreAuthorize("hasRole('PASSENGER')")
    TransitService.Booking book(@AuthenticationPrincipal AuthService.Account account, @Valid @RequestBody BookingRequest input) {
        return transit.book(account.id(), input.tripId(), input.seat(), input.requestKey());
    }

    @GetMapping("/bookings")
    @PreAuthorize("hasRole('PASSENGER')")
    List<TransitService.Booking> bookings(@AuthenticationPrincipal AuthService.Account account) { return transit.bookings(account.id()); }

    @GetMapping("/bookings/disruptions") @PreAuthorize("hasRole('PASSENGER')")
    List<TransitService.Disruption> disruptions(@AuthenticationPrincipal AuthService.Account account) {
        return transit.disruptions(account.id());
    }

    @GetMapping("/bookings/{id}/alternatives") @PreAuthorize("hasRole('PASSENGER')")
    List<JourneyPlanner.JourneyOption> alternatives(@AuthenticationPrincipal AuthService.Account account, @PathVariable String id) {
        return planner.alternatives(transit.disruption(account.id(), id));
    }

    @GetMapping("/replacement-drafts") @PreAuthorize("hasRole('PASSENGER')")
    List<RebookingService.Draft> drafts(@AuthenticationPrincipal AuthService.Account account) {
        return rebooking.list(account.id());
    }

    @PostMapping("/bookings/{id}/replacement-drafts") @PreAuthorize("hasRole('PASSENGER')")
    RebookingService.Draft draft(@AuthenticationPrincipal AuthService.Account account, @PathVariable String id,
                                 @Valid @RequestBody DraftRequest request) {
        return rebooking.create(account.id(),id,request.tripIds());
    }

    @PostMapping("/replacement-drafts/{id}/legs/{position}/confirm") @PreAuthorize("hasRole('PASSENGER')")
    RebookingService.Draft confirmLeg(@AuthenticationPrincipal AuthService.Account account, @PathVariable String id,
                                     @PathVariable int position, @Valid @RequestBody ConfirmLegRequest request) {
        return rebooking.confirm(account.id(),id,position,request.tripId(),request.seat());
    }

    @GetMapping("/replacement-drafts/{id}/remaining") @PreAuthorize("hasRole('PASSENGER')")
    RebookingService.Remaining remaining(@AuthenticationPrincipal AuthService.Account account, @PathVariable String id) {
        return rebooking.remaining(account.id(),id);
    }

    @PostMapping("/replacement-drafts/{id}/replan") @PreAuthorize("hasRole('PASSENGER')")
    RebookingService.Draft replanDraft(@AuthenticationPrincipal AuthService.Account account, @PathVariable String id,
                                       @Valid @RequestBody DraftRequest request) {
        return rebooking.replan(account.id(),id,request.tripIds());
    }

    @PostMapping("/replacement-drafts/{id}/close") @PreAuthorize("hasRole('PASSENGER')")
    RebookingService.Draft closeDraft(@AuthenticationPrincipal AuthService.Account account, @PathVariable String id) {
        return rebooking.close(account.id(),id);
    }

    @DeleteMapping("/bookings/{id}")
    @PreAuthorize("hasRole('PASSENGER')")
    void cancel(@AuthenticationPrincipal AuthService.Account account, @PathVariable String id) { transit.cancel(account.id(), id); }

    @PostMapping("/bookings/{id}/ticket")
    @PreAuthorize("hasRole('PASSENGER')")
    TransitService.Ticket ticket(@AuthenticationPrincipal AuthService.Account account, @PathVariable String id) {
        return transit.ticket(account.id(), id);
    }

    @PostMapping("/board")
    @PreAuthorize("hasRole('INSPECTOR')")
    void board(@AuthenticationPrincipal AuthService.Account account, @Valid @RequestBody BoardRequest input) {
        transit.board(account.id(), input.tripId(), input.code());
    }

    @PostMapping("/stops/{id}/aliases") @PreAuthorize("hasRole('DISPATCHER')")
    void alias(@AuthenticationPrincipal AuthService.Account a, @PathVariable String id, @Valid @RequestBody AliasRequest r) {
        stopNames.add(id, r.language(), r.alias(), a.id());
    }

    @PostMapping("/stops")
    @PreAuthorize("hasRole('DISPATCHER')")
    void stop(@AuthenticationPrincipal AuthService.Account account, @Valid @RequestBody StopRequest input) {
        transit.addStop(input.name(), input.latitude(), input.longitude(), account.id());
    }

    @PostMapping("/trips")
    @PreAuthorize("hasRole('DISPATCHER')")
    void trip(@AuthenticationPrincipal AuthService.Account account, @Valid @RequestBody TripRequest input) {
        transit.addTrip(input.originId(), input.destinationId(), input.departure(), input.arrival(), input.capacity(), input.vehicle(), account.id());
    }

    @GetMapping("/notices")
    List<TransitService.Notice> notices() { return transit.notices(); }

    @PostMapping("/notices")
    @PreAuthorize("hasRole('DISPATCHER')")
    void notice(@AuthenticationPrincipal AuthService.Account account, @Valid @RequestBody NoticeRequest input) {
        transit.notice(input.body(), account.id());
    }

    @PostMapping("/grants")
    @PreAuthorize("hasRole('PASSENGER')")
    void grant(@AuthenticationPrincipal AuthService.Account account, @Valid @RequestBody GrantRequest input) {
        transit.grant(account.id(), input.observerName(), input.expiresAt());
    }

    @DeleteMapping("/grants/{observerId}")
    @PreAuthorize("hasRole('PASSENGER')")
    void revoke(@AuthenticationPrincipal AuthService.Account account, @PathVariable String observerId) {
        transit.revoke(account.id(), observerId);
    }

    @GetMapping("/observations")
    @PreAuthorize("hasRole('OBSERVER')")
    List<TransitService.Observation> observations(@AuthenticationPrincipal AuthService.Account account) {
        return transit.observations(account.id());
    }

    @GetMapping("/trips/{id}/availability")
    TransitService.Availability availability(@PathVariable String id) { return transit.availability(id); }

    @GetMapping("/trip-cancellations")
    List<TransitService.TripCancellation> cancellations() { return transit.cancellations(false); }

    @GetMapping("/dispatch/cancellations") @PreAuthorize("hasRole('DISPATCHER')")
    List<TransitService.TripCancellation> internalCancellations() { return transit.cancellations(true); }

    @PostMapping("/trips/{id}/cancel") @PreAuthorize("hasRole('DISPATCHER')")
    void cancelTrip(@AuthenticationPrincipal AuthService.Account account, @PathVariable String id,
                    @Valid @RequestBody TripCancelRequest input) {
        transit.cancelTrip(id, input.reason(), input.category() == null ? "OTHER" : input.category(), account.id());
    }

    @PostMapping("/trips/{id}/simulate")
    @PreAuthorize("hasRole('DISPATCHER')")
    void simulate(@AuthenticationPrincipal AuthService.Account account, @PathVariable String id, @Valid @RequestBody DelayRequest input) {
        transit.simulate(id, input.seconds(), input.progress(), account.id());
    }

    @PostMapping("/trips/{id}/reroute")
    @PreAuthorize("hasRole('DISPATCHER')")
    void reroute(@AuthenticationPrincipal AuthService.Account account, @PathVariable String id, @Valid @RequestBody RerouteRequest input) {
        transit.reroute(id, input.destinationId(), input.arrival(), account.id());
    }

    @PostMapping("/assignments")
    @PreAuthorize("hasRole('DISPATCHER')")
    void assign(@AuthenticationPrincipal AuthService.Account account, @Valid @RequestBody AssignmentRequest input) {
        transit.assign(input.inspectorId(), input.tripId(), account.id());
    }

    @PostMapping("/assistant")
    AssistantService.Answer ask(@AuthenticationPrincipal AuthService.Account account, @Valid @RequestBody AssistantService.Question input) {
        return assistant.answer(input, account.id());
    }
}
