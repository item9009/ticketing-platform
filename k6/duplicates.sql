-- k6 부하 테스트(#46)가 만든 공연(제목 'k6-...')에서 CONFIRMED 예매가 둘 이상인 좌석을 센다.
-- k6 요약의 "중복 예매" 값(성공 응답 수 - RESERVED 좌석 수)을 DB 기준으로 다시 확인하는 쿼리다.
--
-- 실행: docker exec ticketing-mysql mysql -uticketing -pticketing ticketing < k6/duplicates.sql
select p.title                       as run,
       count(*)                      as duplicated_seats,
       sum(t.confirmed - 1)          as extra_reservations
from (
    select s.performance_id, rs.schedule_seat_id, count(*) as confirmed
    from reservation_seat rs
             join reservation r on r.id = rs.reservation_id and r.status = 'CONFIRMED'
             join schedule s on s.id = r.schedule_id
    group by s.performance_id, rs.schedule_seat_id
    having count(*) > 1
) t
         join performance p on p.id = t.performance_id
where p.title like 'k6-%'
group by p.title
order by p.title;
