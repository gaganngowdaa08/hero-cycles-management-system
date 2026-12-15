USE hero_cycles;

CREATE TABLE IF NOT EXISTS products (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(150) NOT NULL,
  category VARCHAR(40) NOT NULL,
  description VARCHAR(500),
  active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS components (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(150) NOT NULL,
  component_type VARCHAR(60) NOT NULL,
  specifications JSON NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS product_components (
  product_id BIGINT NOT NULL,
  component_id BIGINT NOT NULL,
  default_quantity INT NOT NULL DEFAULT 1,
  required BOOLEAN NOT NULL DEFAULT TRUE,
  PRIMARY KEY(product_id, component_id),
  FOREIGN KEY(product_id) REFERENCES products(id),
  FOREIGN KEY(component_id) REFERENCES components(id),
  CHECK(default_quantity > 0)
);

CREATE TABLE IF NOT EXISTS price_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  component_id BIGINT NOT NULL,
  price DECIMAL(12,2) NOT NULL,
  valid_from DATE NOT NULL,
  valid_to DATE NULL,
  FOREIGN KEY(component_id) REFERENCES components(id),
  CHECK(price >= 0),
  CHECK(valid_to IS NULL OR valid_to >= valid_from),
  INDEX idx_price_dates(component_id, valid_from, valid_to)
);

CREATE TABLE IF NOT EXISTS promotions (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(100) NOT NULL,
  discount_type VARCHAR(20) NOT NULL,
  discount_value DECIMAL(10,2) NOT NULL,
  start_date DATE NOT NULL,
  end_date DATE NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  priority INT NOT NULL DEFAULT 1,
  min_order_value DECIMAL(12,2) NOT NULL DEFAULT 0,
  max_discount DECIMAL(12,2) NULL,
  CHECK(discount_value >= 0),
  CHECK(end_date >= start_date),
  CHECK(discount_type IN ('PERCENTAGE','FIXED'))
);

CREATE TABLE IF NOT EXISTS inventory (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  component_id BIGINT NOT NULL,
  godown VARCHAR(100) NOT NULL,
  quantity INT NOT NULL DEFAULT 0,
  reorder_level INT NOT NULL DEFAULT 5,
  FOREIGN KEY(component_id) REFERENCES components(id),
  UNIQUE(component_id, godown),
  CHECK(quantity >= 0)
);

CREATE TABLE IF NOT EXISTS quotations (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  customer_name VARCHAR(150) NOT NULL,
  product_id BIGINT NOT NULL,
  base_total DECIMAL(12,2) NOT NULL,
  discount_total DECIMAL(12,2) NOT NULL,
  discounted_total DECIMAL(12,2) NOT NULL,
  tax_percent DECIMAL(5,2) NOT NULL,
  tax_total DECIMAL(12,2) NOT NULL,
  final_total DECIMAL(12,2) NOT NULL,
  promotion_name VARCHAR(100),
  status VARCHAR(30) NOT NULL DEFAULT 'GENERATED',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY(product_id) REFERENCES products(id)
);

CREATE TABLE IF NOT EXISTS quotation_items (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  quotation_id BIGINT NOT NULL,
  component_id BIGINT NOT NULL,
  component_name_snapshot VARCHAR(150) NOT NULL,
  quantity INT NOT NULL,
  unit_price DECIMAL(12,2) NOT NULL,
  base_total DECIMAL(12,2) NOT NULL,
  discount_amount DECIMAL(12,2) NOT NULL,
  final_total DECIMAL(12,2) NOT NULL,
  FOREIGN KEY(quotation_id) REFERENCES quotations(id),
  FOREIGN KEY(component_id) REFERENCES components(id)
);

INSERT IGNORE INTO products(id,name,category,description) VALUES
(1,'Hero Geared Cycle','GEARED','Standard geared cycle configuration'),
(2,'Hero Electric Cycle','ELECTRIC','Electric cycle with battery and motor options');

INSERT IGNORE INTO components(id,name,component_type,specifications) VALUES
(1,'Cycle Frame','FRAME',JSON_OBJECT('material','Steel','size','M')),
(2,'Gear Set','GEAR',JSON_OBJECT('speeds',7)),
(3,'Tyres','TYRE',JSON_OBJECT('size','26 inch')),
(4,'Brake Set','BRAKE',JSON_OBJECT('type','Disc')),
(5,'Seat','SEAT',JSON_OBJECT('type','Comfort')),
(6,'Battery Pack','BATTERY',JSON_OBJECT('voltage','48V','capacity','15Ah')),
(7,'Electric Motor','MOTOR',JSON_OBJECT('power','250W','torque','40Nm')),
(8,'Charger','CHARGER',JSON_OBJECT('output','48V')),
(9,'Controller','CONTROLLER',JSON_OBJECT('voltage','48V'));

INSERT IGNORE INTO product_components(product_id,component_id,default_quantity,required) VALUES
(1,1,1,TRUE),(1,2,1,TRUE),(1,3,2,TRUE),(1,4,1,TRUE),(1,5,1,TRUE),
(2,1,1,TRUE),(2,3,2,TRUE),(2,4,1,TRUE),(2,5,1,TRUE),
(2,6,1,TRUE),(2,7,1,TRUE),(2,8,1,TRUE),(2,9,1,TRUE);

INSERT INTO price_history(component_id,price,valid_from,valid_to)
SELECT 1,1500,'2026-01-01',NULL WHERE NOT EXISTS (SELECT 1 FROM price_history WHERE component_id=1);
INSERT INTO price_history(component_id,price,valid_from,valid_to)
SELECT 2,1200,'2026-01-01',NULL WHERE NOT EXISTS (SELECT 1 FROM price_history WHERE component_id=2);
INSERT INTO price_history(component_id,price,valid_from,valid_to)
SELECT 3,230,'2026-12-01',NULL WHERE NOT EXISTS (SELECT 1 FROM price_history WHERE component_id=3);
INSERT INTO price_history(component_id,price,valid_from,valid_to)
SELECT 4,350,'2026-01-01',NULL WHERE NOT EXISTS (SELECT 1 FROM price_history WHERE component_id=4);
INSERT INTO price_history(component_id,price,valid_from,valid_to)
SELECT 5,300,'2026-01-01',NULL WHERE NOT EXISTS (SELECT 1 FROM price_history WHERE component_id=5);
INSERT INTO price_history(component_id,price,valid_from,valid_to)
SELECT 6,6500,'2026-01-01',NULL WHERE NOT EXISTS (SELECT 1 FROM price_history WHERE component_id=6);
INSERT INTO price_history(component_id,price,valid_from,valid_to)
SELECT 7,4500,'2026-01-01',NULL WHERE NOT EXISTS (SELECT 1 FROM price_history WHERE component_id=7);
INSERT INTO price_history(component_id,price,valid_from,valid_to)
SELECT 8,1200,'2026-01-01',NULL WHERE NOT EXISTS (SELECT 1 FROM price_history WHERE component_id=8);
INSERT INTO price_history(component_id,price,valid_from,valid_to)
SELECT 9,900,'2026-01-01',NULL WHERE NOT EXISTS (SELECT 1 FROM price_history WHERE component_id=9);

INSERT IGNORE INTO inventory(component_id,godown,quantity,reorder_level) VALUES
(1,'Bengaluru Central',100,10),(2,'Bengaluru Central',60,8),
(3,'Bengaluru Central',200,20),(4,'Bengaluru Central',75,10),
(5,'Bengaluru Central',90,10),(6,'Bengaluru Central',25,5),
(7,'Bengaluru Central',30,5),(8,'Bengaluru Central',20,4),
(9,'Bengaluru Central',25,5);

INSERT INTO promotions(name,discount_type,discount_value,start_date,end_date,active,priority,min_order_value,max_discount)
SELECT 'Christmas Offer','PERCENTAGE',10,'2026-12-20','2026-12-31',TRUE,10,1000,1000
WHERE NOT EXISTS (SELECT 1 FROM promotions WHERE name='Christmas Offer');
INSERT INTO promotions(name,discount_type,discount_value,start_date,end_date,active,priority,min_order_value,max_discount)
SELECT 'Demo Welcome Offer','PERCENTAGE',5,'2026-01-01','2027-12-31',TRUE,1,1000,500
WHERE NOT EXISTS (SELECT 1 FROM promotions WHERE name='Demo Welcome Offer');
