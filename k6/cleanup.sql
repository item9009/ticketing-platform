-- k6 부하 테스트(#46)가 만든 공연·회원 데이터를 지운다. 측정을 여러 번 돌려도 테이블 크기가 같게 유지되도록
-- compare.ps1이 실행 사이마다 호출한다 (뒤에 도는 방식이 데이터가 많아 불리해지는 것을 막는다).
-- 관리자 계정(k6-admin@example.com 같은 개발용 계정)은 지우지 않는다: 회원 이메일은 'k6-<실행 id>-<번호>@example.com' 형식이다.
delete rs from reservation_seat rs
    join reservation r on r.id = rs.reservation_id
    join schedule s on s.id = r.schedule_id
    join performance p on p.id = s.performance_id
where p.title like 'k6-%';

delete r from reservation r
    join schedule s on s.id = r.schedule_id
    join performance p on p.id = s.performance_id
where p.title like 'k6-%';

delete ss from schedule_seat ss
    join schedule s on s.id = ss.schedule_id
    join performance p on p.id = s.performance_id
where p.title like 'k6-%';

delete s from schedule s
    join performance p on p.id = s.performance_id
where p.title like 'k6-%';

delete sg from seat_grade sg
    join performance p on p.id = sg.performance_id
where p.title like 'k6-%';

delete from performance where title like 'k6-%';

delete from member where email like 'k6-%-%@example.com';
