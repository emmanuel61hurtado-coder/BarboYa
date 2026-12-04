-- BarboYa no transporta pasajeros: esas cuentas pasan a ser de domiciliario y
-- deben verificarse como tal antes de operar

UPDATE users
   SET role = 'COURIER',
       status = CASE WHEN status = 'SUSPENDED' THEN status ELSE 'PENDING_VERIFICATION' END,
       version = version + 1
 WHERE role IN ('MOTO_DRIVER', 'CAR_DRIVER');

ALTER TABLE users DROP CONSTRAINT users_role_check;
ALTER TABLE users ADD CONSTRAINT users_role_check
    CHECK (role IN ('CUSTOMER', 'COURIER', 'RESTAURANT', 'STORE', 'ADMIN', 'SUPERADMIN'));
