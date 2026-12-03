-- Demo contacts used by the fixture adapter and dashboard.
-- "Ramesh Kumar" and "Ramesh Stores" intentionally make a bare "Ramesh" name ambiguous.

INSERT INTO contacts (name, normalized_name, phone_number, notes, archived, created_at, updated_at, version)
VALUES ('Ramesh Kumar', 'ramesh kumar', '+919876543210', 'Regular customer', FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0);

INSERT INTO contacts (name, normalized_name, phone_number, notes, archived, created_at, updated_at, version)
VALUES ('Ramesh Stores', 'ramesh stores', NULL, 'Wholesale supplier', FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0);

INSERT INTO contacts (name, normalized_name, phone_number, notes, archived, created_at, updated_at, version)
VALUES ('Sunita Devi', 'sunita devi', '+919812345678', 'Weekly khata customer', FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0);

INSERT INTO contacts (name, normalized_name, phone_number, notes, archived, created_at, updated_at, version)
VALUES ('Sharma Kirana', 'sharma kirana', NULL, 'Local kirana shop', FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0);

INSERT INTO contacts (name, normalized_name, phone_number, notes, archived, created_at, updated_at, version)
VALUES ('Asha Transport', 'asha transport', NULL, 'Delivery tempo operator', FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0);
