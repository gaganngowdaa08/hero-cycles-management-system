package com.herocycles.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.sql.*;
import java.util.*;

/** Additive, repeatable migration: existing MySQL Docker volumes are never wiped. */
@Component
public class DatabaseUpgrade implements ApplicationRunner {
    private final JdbcTemplate db;
    public DatabaseUpgrade(JdbcTemplate db) { this.db=db; }

    private void ensureColumn(String table, String column, String definition) {
        Boolean exists=db.execute((org.springframework.jdbc.core.ConnectionCallback<Boolean>) connection -> {
            try(ResultSet columns=connection.getMetaData().getColumns(connection.getCatalog(),null,table,column)) {
                return columns.next();
            }
        });
        if(!Boolean.TRUE.equals(exists)) db.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
    }
    @Override @Transactional
    public void run(ApplicationArguments args) {
        ensureColumn("quotations","archived","BOOLEAN NOT NULL DEFAULT FALSE");
        ensureColumn("quotations","cycle_quantity","INT NOT NULL DEFAULT 1");
        ensureColumn("quotations","color","VARCHAR(60) NULL");
        ensureColumn("quotations","coupon_code","VARCHAR(60) NULL");
        ensureColumn("promotions","code","VARCHAR(60) NULL");
        ensureColumn("promotions","auto_apply","BOOLEAN NOT NULL DEFAULT FALSE");
        ensureColumn("promotions","applicable_category","VARCHAR(40) NULL");
        ensureColumn("promotions","description","VARCHAR(250) NULL");
        db.execute("CREATE TABLE IF NOT EXISTS product_colors (id BIGINT PRIMARY KEY AUTO_INCREMENT, product_id BIGINT NOT NULL, color_name VARCHAR(60) NOT NULL, hex_color VARCHAR(12) NOT NULL, UNIQUE KEY uk_color(product_id,color_name), FOREIGN KEY(product_id) REFERENCES products(id))");
        db.execute("CREATE TABLE IF NOT EXISTS inventory_movements (id BIGINT PRIMARY KEY AUTO_INCREMENT, inventory_id BIGINT NOT NULL, component_id BIGINT NOT NULL, godown VARCHAR(100) NOT NULL, change_quantity INT NOT NULL, reason VARCHAR(250) NOT NULL, reference_type VARCHAR(30) NOT NULL, reference_id BIGINT NULL, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, INDEX idx_inventory_movement(inventory_id,created_at))");
        // Preserve old customer quotes, stock, and historical prices.
        db.update("UPDATE promotions SET code='WELCOME5',auto_apply=FALSE,description='Manual welcome coupon' WHERE name='Demo Welcome Offer' AND code IS NULL");
        db.update("UPDATE promotions SET code='XMAS10',auto_apply=FALSE,description='Seasonal Christmas coupon' WHERE name='Christmas Offer' AND code IS NULL");
        Object[][] models={
            {3,"Hero Urban Commuter","STANDARD","Practical city-cycle configuration"},
            {4,"Hero Classic Roadster","STANDARD","Comfort-focused urban configuration"},
            {5,"Hero Mountain Explorer","GEARED","Trail-ready geared configuration"},
            {6,"Hero Trail Sprint","GEARED","Lightweight active-riding configuration"},
            {7,"Hero E-City","ELECTRIC","Electric city-commuting configuration"},
            {8,"Hero E-Trail","ELECTRIC","Electric adventure configuration"}
        };
        for(Object[] m:models) db.update("INSERT IGNORE INTO products(id,name,category,description) VALUES (?,?,?,?)",m);
        Object[][] parts={
            {10,"Handlebar Set","HANDLEBAR",480}, {11,"Pedal Set","PEDAL",360},
            {12,"Chain Kit","CHAIN",410}, {13,"LED Light Kit","ACCESSORY",720},
            {14,"Brake Pads","BRAKE",120}, {15,"Mudguard Set","ACCESSORY",290}
        };
        for(Object[] part:parts){
            long id=((Number)part[0]).longValue();
            db.update("INSERT IGNORE INTO components(id,name,component_type,specifications) VALUES (?,?,?,JSON_OBJECT('sample',TRUE))",id,part[1],part[2]);
            db.update("INSERT INTO price_history(component_id,price,valid_from,valid_to) SELECT ?,?,'2026-01-01',NULL WHERE NOT EXISTS(SELECT 1 FROM price_history WHERE component_id=?)",id,part[3],id);
            db.update("INSERT IGNORE INTO inventory(component_id,godown,quantity,reorder_level) VALUES (?,'Bengaluru Central',60,10)",id);
        }
        // Original two cycles retain their component configuration, with optional brake pads for detailed BOM examples.
        for(int product=1;product<=8;product++) {
            if(product>=3) {
                int[] base=(product==3||product==4)?new int[]{1,3,4,5,10,11,12,14,15}:
                    (product==5||product==6)?new int[]{1,2,3,4,5,10,11,12,14,13}:
                    new int[]{1,3,4,5,6,7,8,9,10,11,14,13};
                for(int part:base){
                    int qty=(part==3||part==14)?2:1;
                    db.update("INSERT IGNORE INTO product_components(product_id,component_id,default_quantity,required) VALUES (?,?,?,TRUE)",product,part,qty);
                }
            } else db.update("INSERT IGNORE INTO product_components(product_id,component_id,default_quantity,required) VALUES (?,14,5,FALSE)",product);
            String[] colors={"Matte Black:#1d2939","Hero Red:#dc3b39","Pearl White:#e8e8e8","Electric Blue:#2776cc"};
            for(String c:colors){String[] v=c.split(":");db.update("INSERT IGNORE INTO product_colors(product_id,color_name,hex_color) VALUES (?,?,?)",product,v[0],v[1]);}
        }
        db.update("INSERT INTO promotions(name,code,discount_type,discount_value,start_date,end_date,active,priority,min_order_value,max_discount,auto_apply,applicable_category,description) SELECT 'Electric Upgrade','ELECTRIC500','FIXED',500,'2026-01-01','2028-12-31',TRUE,5,10000,500,FALSE,'ELECTRIC','Valid only on eligible electric cycles' WHERE NOT EXISTS(SELECT 1 FROM promotions WHERE code='ELECTRIC500')");
        Integer couponIndex=db.queryForObject("SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='promotions' AND index_name='idx_promotion_code'",Integer.class);
        if(couponIndex!=null&&couponIndex==0)db.execute("CREATE UNIQUE INDEX idx_promotion_code ON promotions(code)");
    }
}
