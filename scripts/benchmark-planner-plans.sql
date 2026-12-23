-- Read-only plans matching JourneyPlanner and TransitService queries.
SET @start = UNIX_TIMESTAMP();
SET @end = @start + 172800;
EXPLAIN ANALYZE SELECT id,origin_id,destination_id,departure,arrival,capacity,vehicle
FROM trips WHERE NOT EXISTS (SELECT 1 FROM trip_cancellations c WHERE c.trip_id=trips.id)
AND departure>=@start AND departure<=@end ORDER BY departure,id LIMIT 20001;
EXPLAIN ANALYZE SELECT id,origin_id,destination_id,departure,arrival,capacity,vehicle
FROM trips WHERE NOT EXISTS (SELECT 1 FROM trip_cancellations c WHERE c.trip_id=trips.id)
AND departure>=@start AND departure<=@end
AND (SELECT COUNT(*) FROM seat_claims s WHERE s.trip_id=trips.id)<capacity
ORDER BY departure,id LIMIT 20001;
EXPLAIN ANALYZE SELECT id,origin_id,destination_id,departure,arrival,capacity,vehicle
FROM trips WHERE NOT EXISTS (SELECT 1 FROM trip_cancellations c WHERE c.trip_id=trips.id)
AND departure>=@start AND departure<=@end ORDER BY departure,id;
SELECT departure,id INTO @cursor_departure,@cursor_id FROM trips
WHERE NOT EXISTS (SELECT 1 FROM trip_cancellations c WHERE c.trip_id=trips.id)
AND departure>=@start AND departure<=@end
ORDER BY departure,id LIMIT 1 OFFSET 99;
EXPLAIN ANALYZE SELECT id,origin_id,destination_id,departure,arrival,capacity,vehicle
FROM trips WHERE NOT EXISTS (SELECT 1 FROM trip_cancellations c WHERE c.trip_id=trips.id)
AND departure>=@start AND departure<=@end
AND (departure>@cursor_departure OR (departure=@cursor_departure AND id>@cursor_id))
ORDER BY departure,id LIMIT 101;
