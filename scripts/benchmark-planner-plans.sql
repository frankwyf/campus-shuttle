-- Read-only plans matching JourneyPlanner and TransitService queries.
SET @start = UNIX_TIMESTAMP(), @end = @start + 172800;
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
EXPLAIN ANALYZE SELECT id,origin_id,destination_id,departure,arrival,capacity,vehicle
FROM trips WHERE NOT EXISTS (SELECT 1 FROM trip_cancellations c WHERE c.trip_id=trips.id)
AND departure>=@start AND departure<=@end
AND (departure>@start OR (departure=@start AND id>'bench-t00000'))
ORDER BY departure,id LIMIT 101;
