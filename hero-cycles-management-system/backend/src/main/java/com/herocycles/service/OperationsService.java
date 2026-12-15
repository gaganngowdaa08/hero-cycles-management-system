package com.herocycles.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class OperationsService {
    private final JdbcTemplate db;
    public OperationsService(JdbcTemplate db){this.db=db;}

    @Transactional
    public void adjustInventory(long componentId,String godown,int delta,String reason){
        if(godown==null||godown.isBlank()||godown.length()>100)throw new IllegalArgumentException("Godown is required (max 100 characters)");
        if(delta==0||Math.abs((long)delta)>100000)throw new IllegalArgumentException("Adjustment must be non-zero and at most 100,000 units");
        if(reason==null||reason.trim().length()<3||reason.length()>250)throw new IllegalArgumentException("Enter an adjustment reason (3–250 characters)");
        Integer part=db.queryForObject("SELECT COUNT(*) FROM components WHERE id=? AND active=TRUE",Integer.class,componentId);
        if(part==null||part==0)throw new IllegalArgumentException("Component not found");
        db.update("INSERT IGNORE INTO inventory(component_id,godown,quantity,reorder_level) VALUES (?,?,0,5)",componentId,godown.trim());
        Map<String,Object> stock=db.queryForMap("SELECT id,quantity FROM inventory WHERE component_id=? AND godown=? FOR UPDATE",componentId,godown.trim());
        int current=((Number)stock.get("quantity")).intValue();
        if((long)current+delta<0)throw new IllegalArgumentException("Cannot reduce below zero: "+current+" available");
        db.update("UPDATE inventory SET quantity=quantity+? WHERE id=?",delta,stock.get("id"));
        movement(((Number)stock.get("id")).longValue(),componentId,godown.trim(),delta,reason.trim(),"MANUAL",null);
    }
    private void movement(long stockId,long componentId,String godown,int delta,String reason,String type,Long reference){
        db.update("INSERT INTO inventory_movements(inventory_id,component_id,godown,change_quantity,reason,reference_type,reference_id) VALUES(?,?,?,?,?,?,?)",stockId,componentId,godown,delta,reason,type,reference);
    }
    @Transactional
    public void confirmQuotation(long id){
        Map<String,Object> header=quoteLock(id);
        if(!"GENERATED".equals(header.get("status")))throw new IllegalStateException("Only draft quotations can be confirmed");
        int cycles=((Number)header.get("cycle_quantity")).intValue();
        List<Map<String,Object>> lines=db.queryForList("SELECT component_id,component_name_snapshot,quantity FROM quotation_items WHERE quotation_id=? ORDER BY component_id",id);
        // Lock all component stock rows before deducting. Any exception rolls back everything.
        List<Runnable> deductions=new ArrayList<>();
        for(Map<String,Object> line:lines){
            long componentId=((Number)line.get("component_id")).longValue();
            int remaining=Math.multiplyExact(((Number)line.get("quantity")).intValue(),cycles);
            List<Map<String,Object>> godowns=db.queryForList("SELECT id,godown,quantity FROM inventory WHERE component_id=? ORDER BY id FOR UPDATE",componentId);
            int available=godowns.stream().mapToInt(r->((Number)r.get("quantity")).intValue()).sum();
            if(available<remaining)throw new IllegalArgumentException("Insufficient stock for "+line.get("component_name_snapshot")+". Need "+remaining+", available "+available);
            for(Map<String,Object> godown:godowns){
                int take=Math.min(remaining,((Number)godown.get("quantity")).intValue());
                if(take==0)continue;
                long inventoryId=((Number)godown.get("id")).longValue();String name=(String)godown.get("godown");
                deductions.add(()->{
                    db.update("UPDATE inventory SET quantity=quantity-? WHERE id=?",take,inventoryId);
                    movement(inventoryId,componentId,name,-take,"Quotation confirmed #"+id,"QUOTE_CONFIRM",id);
                });
                remaining-=take;
                if(remaining==0)break;
            }
        }
        deductions.forEach(Runnable::run);
        db.update("UPDATE quotations SET status='CONFIRMED' WHERE id=?",id);
    }
    @Transactional
    public void cancelQuotation(long id){
        Map<String,Object> header=quoteLock(id);
        String status=(String)header.get("status");
        if("CANCELLED".equals(status))throw new IllegalStateException("Quotation is already cancelled");
        if("CONFIRMED".equals(status)){
            List<Map<String,Object>> movements=db.queryForList("SELECT inventory_id,component_id,godown,change_quantity FROM inventory_movements WHERE reference_type='QUOTE_CONFIRM' AND reference_id=?",id);
            for(Map<String,Object> m:movements){
                int restore=-((Number)m.get("change_quantity")).intValue();
                long stockId=((Number)m.get("inventory_id")).longValue();long componentId=((Number)m.get("component_id")).longValue();String godown=(String)m.get("godown");
                db.update("UPDATE inventory SET quantity=quantity+? WHERE id=?",restore,stockId);
                movement(stockId,componentId,godown,restore,"Quotation cancellation #"+id,"QUOTE_CANCEL",id);
            }
        }
        db.update("UPDATE quotations SET status='CANCELLED' WHERE id=?",id);
    }
    @Transactional
    public void deleteDraft(long id){
        Map<String,Object> header=quoteLock(id);
        if("CANCELLED".equals(header.get("status"))){
            db.update("UPDATE quotations SET archived=TRUE WHERE id=?",id);
            return;
        }
        if(!"GENERATED".equals(header.get("status")))throw new IllegalStateException("Cancel confirmed orders before deleting.");
        db.update("DELETE FROM quotation_items WHERE quotation_id=?",id);
        db.update("DELETE FROM quotations WHERE id=?",id);
    }
    private Map<String,Object> quoteLock(long id){
        List<Map<String,Object>> rows=db.queryForList("SELECT id,status,cycle_quantity FROM quotations WHERE id=? AND archived=FALSE FOR UPDATE",id);
        if(rows.isEmpty())throw new NoSuchElementException("Quotation not found");return rows.get(0);
    }
}
