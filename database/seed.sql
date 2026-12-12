INSERT IGNORE INTO areas(name) VALUES ('Campus'),('Mirpur 10'),('Dhanmondi'),('Uttara'),('Gulshan');
INSERT IGNORE INTO locations(area_id,name) SELECT id,'Main Gate' FROM areas WHERE name='Campus';
INSERT IGNORE INTO locations(area_id,name) SELECT id,'Central Stop' FROM areas WHERE name<>'Campus';
-- Generate synthetic roster rows with RosterSeed.java so activation codes are hashed.
INSERT IGNORE INTO areas(name) VALUES ('Sylhet'),('Gazipur'),('Chattogram');
INSERT IGNORE INTO locations(area_id,name) SELECT id,'Central Stop' FROM areas WHERE name IN ('Sylhet','Gazipur','Chattogram');
