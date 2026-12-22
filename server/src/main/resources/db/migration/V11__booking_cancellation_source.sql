ALTER TABLE bookings ADD COLUMN cancellation_source VARCHAR(12);
UPDATE bookings SET cancellation_source='TRIP'
WHERE booking_state='CANCELLED' AND trip_id IN (SELECT trip_id FROM trip_cancellations);
