package app.shuttle;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = {"spring.profiles.active=demo", "SHUTTLE_DEMO_PASSWORD=integration-test-password",
    "spring.datasource.url=jdbc:h2:mem:permissions;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
class PermissionBoundaryTest {
    @Autowired AccountService accounts;
    @Autowired TransitService transit;
    @Autowired JdbcTemplate db;

    private AuthService.Account create(String role) {
        return accounts.create("test-" + UUID.randomUUID(), "synthetic-test-password", role, "dispatcher");
    }

    private String trip() {
        String id = TransitService.id();
        long departure = TransitService.now() + 3600;
        db.update("INSERT INTO trips(id,origin_id,destination_id,departure,arrival,capacity,vehicle) VALUES (?,?,?,?,?,?,?)",
            id, "north", "south", departure, departure + 600, 5, "Synthetic");
        return id;
    }

    @Test
    void disableRevokesCrossAccountAccessAndReleasesOnlyFutureUnboardedSeats() {
        var passenger = create("PASSENGER");
        var observer = create("OBSERVER");
        var inspector = create("INSPECTOR");
        String trip = trip();
        transit.assign(inspector.id(), trip, "dispatcher");
        var boarded = transit.book(passenger.id(), trip, 1, TransitService.id());
        transit.board(inspector.id(), trip, transit.ticket(passenger.id(), boarded.id()).code());
        var confirmed = transit.book(passenger.id(), trip, 2, TransitService.id());
        String code = transit.ticket(passenger.id(), confirmed.id()).code();
        transit.grant(passenger.id(), observer.username(), TransitService.now() + 600);
        assertThat(transit.observations(observer.id())).isNotEmpty();
        assertThat(transit.status(trip, observer)).isNotNull();
        accounts.disable(passenger.id(), "dispatcher");
        assertThat(transit.observations(observer.id())).isEmpty();
        assertThatThrownBy(() -> transit.status(trip, observer)).isInstanceOf(ResponseStatusException.class);
        assertThat(transit.bookings(passenger.id())).filteredOn(b -> b.id().equals(boarded.id()))
            .singleElement().extracting(TransitService.Booking::state).isEqualTo("BOARDED");
        assertThat(transit.bookings(passenger.id())).filteredOn(b -> b.id().equals(confirmed.id()))
            .singleElement().extracting(TransitService.Booking::state).isEqualTo("CANCELLED");
        assertThat(transit.availability(trip).availableSeats()).isEqualTo(4);
        assertThatThrownBy(() -> transit.board(inspector.id(), trip, code)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> transit.book(passenger.id(), trip, 3, TransitService.id())).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> transit.grant(passenger.id(), observer.username(), TransitService.now()+600)).isInstanceOf(ResponseStatusException.class);
        accounts.disable(inspector.id(), "dispatcher");
        assertThatThrownBy(() -> transit.assign(inspector.id(), trip, "dispatcher")).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> transit.status(trip, inspector)).isInstanceOf(ResponseStatusException.class);
        accounts.disable(observer.id(), "dispatcher");
        assertThatThrownBy(() -> transit.grant("passenger", observer.username(), TransitService.now()+600)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void passwordResetKeepsGrantsAndCancellationNeverExposesInternalReason() {
        var passenger = create("PASSENGER");
        var observer = create("OBSERVER");
        String trip = trip();
        transit.book(passenger.id(), trip, 1, TransitService.id());
        transit.grant(passenger.id(), observer.username(), TransitService.now()+600);
        accounts.resetPassword(passenger.id(), "replacement-test-password", "dispatcher");
        assertThat(transit.status(trip, observer)).isNotNull();
        transit.cancelTrip(trip, "restricted synthetic note", "WEATHER", "dispatcher");
        assertThat(transit.cancellations(false)).filteredOn(c -> c.tripId().equals(trip)).singleElement()
            .satisfies(c -> { assertThat(c.reason()).isEqualTo("Weather disruption"); assertThat(c.category()).isEqualTo("WEATHER"); });
        assertThat(transit.cancellations(true)).filteredOn(c -> c.tripId().equals(trip)).singleElement()
            .extracting(TransitService.TripCancellation::reason).isEqualTo("restricted synthetic note");
    }

    @Test
    void grantRacingDisableCannotRemainEffective() throws Exception {
        var passenger = create("PASSENGER");
        var observer = create("OBSERVER");
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var grant = pool.submit(() -> {
                start.await();
                try { transit.grant(passenger.id(), observer.username(), TransitService.now()+600); }
                catch (ResponseStatusException expected) { }
                return true;
            });
            var disable = pool.submit(() -> { start.await(); accounts.disable(observer.id(), "dispatcher"); return true; });
            start.countDown(); grant.get(); disable.get();
        }
        assertThat(transit.grants(passenger.id())).isEmpty();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM observer_grants WHERE passenger_id=? AND revoked=0",
            Integer.class, passenger.id())).isZero();
    }
}
