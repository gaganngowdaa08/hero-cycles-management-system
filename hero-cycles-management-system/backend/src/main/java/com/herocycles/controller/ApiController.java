package com.herocycles.controller;

import com.herocycles.dto.QuotationRequest;
import com.herocycles.service.PricingService;
import com.herocycles.service.OperationsService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;
import java.sql.PreparedStatement;
import java.sql.Statement;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api")
public class ApiController {
    private final JdbcTemplate db;
    private final PricingService pricing;
    private final OperationsService operations;
    public ApiController(JdbcTemplate db, PricingService pricing,OperationsService operations) {this.db=db;this.pricing=pricing;this.operations=operations;}
    @GetMapping("/health") public Map<String,String> health(){return Map.of("status","UP","application","hero-cycles-v2");}
    @GetMapping("/products") public List<Map<String,Object>> products(){return db.queryForList("SELECT id,name,category,description FROM products WHERE active=TRUE ORDER BY id");}
    @GetMapping("/products/{id}/components") public List<Map<String,Object>> productComponents(@PathVariable long id){return db.queryForList("SELECT c.id,c.name,c.component_type AS componentType,pc.default_quantity AS defaultQuantity,pc.required FROM product_components pc JOIN components c ON c.id=pc.component_id WHERE pc.product_id=? AND c.active=TRUE ORDER BY c.id",id);}
    @GetMapping("/products/{id}/colors") public List<Map<String,Object>> colors(@PathVariable long id){return db.queryForList("SELECT id,color_name AS name,hex_color AS hex FROM product_colors WHERE product_id=? ORDER BY id",id);}
    @PostMapping("/products") public Map<String,Object> addProduct(@RequestBody Map<String,Object> x){
        String name=str(x,"name"),category=str(x,"category").toUpperCase(Locale.ROOT);
        if(!List.of("STANDARD","GEARED","ELECTRIC").contains(category))throw new IllegalArgumentException("Category must be STANDARD, GEARED, or ELECTRIC");
        if(name.isBlank()||name.length()>150)throw new IllegalArgumentException("Model name is required");
        KeyHolder keys=new GeneratedKeyHolder();
        db.update(connection->{PreparedStatement ps=connection.prepareStatement("INSERT INTO products(name,category,description,active) VALUES(?,?,?,TRUE)",Statement.RETURN_GENERATED_KEYS);ps.setString(1,name);ps.setString(2,category);ps.setString(3,str(x,"description"));return ps;},keys);
        long id=Objects.requireNonNull(keys.getKey()).longValue();
        return Map.of("id",id,"name",name);
    }
    @PutMapping("/products/{id}") public void editProduct(@PathVariable long id,@RequestBody Map<String,Object> x){
        String category=str(x,"category").toUpperCase(Locale.ROOT);
        if(!List.of("STANDARD","GEARED","ELECTRIC").contains(category))throw new IllegalArgumentException("Invalid category");
        if(db.update("UPDATE products SET name=?,category=?,description=? WHERE id=? AND active=TRUE",str(x,"name"),category,str(x,"description"),id)==0)throw new NoSuchElementException("Model not found");
    }
    @DeleteMapping("/products/{id}") public void deleteProduct(@PathVariable long id){if(db.update("UPDATE products SET active=FALSE WHERE id=?",id)==0)throw new NoSuchElementException("Model not found");}
    @Transactional
    @PutMapping("/products/{id}/components") public void editProductComponents(@PathVariable long id,@RequestBody List<Map<String,Object>> rows){
        if(rows.isEmpty())throw new IllegalArgumentException("At least one component is required");
        for(Map<String,Object> x:rows)if(num(x,"defaultQuantity").intValue()<1||num(x,"defaultQuantity").intValue()>100)throw new IllegalArgumentException("Each part quantity must be between 1 and 100");
        db.update("DELETE FROM product_components WHERE product_id=?",id);
        for(Map<String,Object> x:rows)db.update("INSERT INTO product_components(product_id,component_id,default_quantity,required) VALUES(?,?,?,?)",id,num(x,"componentId"),num(x,"defaultQuantity"),bool(x,"required"));
    }
    @PostMapping("/products/{id}/colors") public void addColor(@PathVariable long id,@RequestBody Map<String,Object> x){db.update("INSERT INTO product_colors(product_id,color_name,hex_color) VALUES(?,?,?)",id,str(x,"name"),str(x,"hex"));}
    @PutMapping("/colors/{id}") public void updateColor(@PathVariable long id,@RequestBody Map<String,Object> x){db.update("UPDATE product_colors SET color_name=?,hex_color=? WHERE id=?",str(x,"name"),str(x,"hex"),id);}
    @DeleteMapping("/colors/{id}") public void deleteColor(@PathVariable long id){db.update("DELETE FROM product_colors WHERE id=?",id);}

    @GetMapping("/components") public List<Map<String,Object>> components(){return db.queryForList("SELECT id,name,component_type AS componentType,specifications FROM components WHERE active=TRUE ORDER BY id");}
    @PostMapping("/components") public void addComponent(@RequestBody Map<String,Object> x){
        db.update("INSERT INTO components(name,component_type,specifications,active) VALUES(?,?,JSON_OBJECT(),TRUE)",str(x,"name"),str(x,"componentType"));
    }
    @PutMapping("/components/{id}") public void editComponent(@PathVariable long id,@RequestBody Map<String,Object> x){db.update("UPDATE components SET name=?,component_type=? WHERE id=?",str(x,"name"),str(x,"componentType"),id);}
    @DeleteMapping("/components/{id}") public void deleteComponent(@PathVariable long id){db.update("UPDATE components SET active=FALSE WHERE id=?",id);}

    @GetMapping("/promotions") public List<Map<String,Object>> promotions(){return db.queryForList("SELECT id,name,code,description,discount_type AS discountType,discount_value AS discountValue,start_date AS startDate,end_date AS endDate,active,priority,min_order_value AS minOrderValue,max_discount AS maxDiscount,auto_apply AS autoApply,applicable_category AS applicableCategory FROM promotions ORDER BY id DESC");}
    @PostMapping("/promotions") public void addPromotion(@RequestBody Map<String,Object> x){validatePromotion(x);db.update("INSERT INTO promotions(name,code,description,discount_type,discount_value,start_date,end_date,active,priority,min_order_value,max_discount,auto_apply,applicable_category) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",promotionArgs(x));}
    @PutMapping("/promotions/{id}") public void editPromotion(@PathVariable long id,@RequestBody Map<String,Object> x){validatePromotion(x);Object[] v=promotionArgs(x);Object[] args=Arrays.copyOf(v,v.length+1);args[v.length]=id;if(db.update("UPDATE promotions SET name=?,code=?,description=?,discount_type=?,discount_value=?,start_date=?,end_date=?,active=?,priority=?,min_order_value=?,max_discount=?,auto_apply=?,applicable_category=? WHERE id=?",args)==0)throw new NoSuchElementException("Promotion not found");}
    @DeleteMapping("/promotions/{id}") public void deactivatePromotion(@PathVariable long id){db.update("UPDATE promotions SET active=FALSE WHERE id=?",id);}
    private void validatePromotion(Map<String,Object> x){
        String type=str(x,"discountType");BigDecimal value=decimal(x,"discountValue");String code=str(x,"code");
        if(str(x,"name").isBlank()||code.isBlank())throw new IllegalArgumentException("Promotion name and coupon code are required");
        if(code.length()>60||!code.matches("[A-Za-z0-9_-]{2,60}"))throw new IllegalArgumentException("Coupon code must contain 2–60 letters, numbers, hyphens or underscores");
        if(decimal(x,"minOrderValue").signum()<0||(!str(x,"maxDiscount").isBlank()&&decimal(x,"maxDiscount").signum()<0))throw new IllegalArgumentException("Minimum spend and discount cap must be non-negative");
        if(!List.of("FIXED","PERCENTAGE").contains(type)||value.signum()<0||(type.equals("PERCENTAGE")&&value.compareTo(new BigDecimal("100"))>0))throw new IllegalArgumentException("Invalid discount value/type");
        if(LocalDate.parse(str(x,"endDate")).isBefore(LocalDate.parse(str(x,"startDate"))))throw new IllegalArgumentException("End date must follow start date");
        if(!str(x,"applicableCategory").isBlank()&&!List.of("STANDARD","GEARED","ELECTRIC").contains(str(x,"applicableCategory")))throw new IllegalArgumentException("Invalid category");
    }
    private Object[] promotionArgs(Map<String,Object> x){return new Object[]{str(x,"name"),str(x,"code").toUpperCase(Locale.ROOT),str(x,"description"),str(x,"discountType"),decimal(x,"discountValue"),Date.valueOf(str(x,"startDate")),Date.valueOf(str(x,"endDate")),bool(x,"active"),num(x,"priority"),decimal(x,"minOrderValue"),str(x,"maxDiscount").isBlank()?null:decimal(x,"maxDiscount"),false,str(x,"applicableCategory").isBlank()?null:str(x,"applicableCategory")};}

    @GetMapping("/inventory") public List<Map<String,Object>> inventory(){return db.queryForList("SELECT i.id,i.component_id AS componentId,c.name AS component,c.component_type AS componentType,i.godown,i.quantity,i.reorder_level AS reorderLevel FROM inventory i JOIN components c ON c.id=i.component_id WHERE c.active=TRUE ORDER BY c.name,i.godown");}
    @PostMapping("/inventory/adjust") public void adjustInventory(@RequestBody Map<String,Object> x){operations.adjustInventory(num(x,"componentId").longValue(),str(x,"godown"),num(x,"change").intValue(),str(x,"reason"));}
    @PutMapping("/inventory/{id}/reorder") public void reorder(@PathVariable long id,@RequestBody Map<String,Object> x){int threshold=num(x,"reorderLevel").intValue();if(threshold<0)throw new IllegalArgumentException("Reorder level must be non-negative");db.update("UPDATE inventory SET reorder_level=? WHERE id=?",threshold,id);}
    @GetMapping("/inventory/movements") public List<Map<String,Object>> movements(){return db.queryForList("SELECT m.id,c.name AS component,m.godown,m.change_quantity AS changeQuantity,m.reason,m.reference_type AS referenceType,m.reference_id AS referenceId,m.created_at AS createdAt FROM inventory_movements m JOIN components c ON c.id=m.component_id ORDER BY m.id DESC LIMIT 200");}

    @GetMapping("/prices") public List<Map<String,Object>> prices(){return db.queryForList("SELECT h.id,h.component_id AS componentId,c.name AS component,h.price,h.valid_from AS validFrom,h.valid_to AS validTo FROM price_history h JOIN components c ON c.id=h.component_id ORDER BY c.name,h.valid_from DESC");}
    @Transactional
    @PostMapping("/prices") public void newPrice(@RequestBody Map<String,Object> x){
        long componentId=num(x,"componentId").longValue();BigDecimal amount=decimal(x,"price");LocalDate from=LocalDate.parse(str(x,"validFrom"));
        if(amount.signum()<0)throw new IllegalArgumentException("Price cannot be negative");
        List<Map<String,Object>> history=db.queryForList("SELECT id,valid_from,valid_to FROM price_history WHERE component_id=? ORDER BY valid_from DESC FOR UPDATE",componentId);
        if(!history.isEmpty()){
            LocalDate last=((Date)history.get(0).get("valid_from")).toLocalDate();
            if(!from.isAfter(last))throw new IllegalArgumentException("New price date must follow latest price start: "+last);
            if(history.get(0).get("valid_to")==null)db.update("UPDATE price_history SET valid_to=? WHERE id=?",Date.valueOf(from.minusDays(1)),history.get(0).get("id"));
            else if(!from.isAfter(((Date)history.get(0).get("valid_to")).toLocalDate()))throw new IllegalArgumentException("Price date overlaps an existing range");
        }
        db.update("INSERT INTO price_history(component_id,price,valid_from,valid_to) VALUES(?,?,?,NULL)",componentId,amount,Date.valueOf(from));
    }

    @PostMapping("/pricing/preview") public Map<String,Object> preview(@Valid @RequestBody QuotationRequest request){return pricing.preview(request);}
    @PostMapping("/pricing/calculate") public Map<String,Object> calculate(@Valid @RequestBody QuotationRequest request){return pricing.createQuotation(request);}
    @PutMapping("/quotations/{id}") public Map<String,Object> update(@PathVariable long id,@Valid @RequestBody QuotationRequest request){return pricing.updateQuotation(id,request);}
    @GetMapping("/quotations") public List<Map<String,Object>> quotations(){return db.queryForList("SELECT q.id,q.customer_name AS customerName,q.product_id AS productId,p.name AS product,q.cycle_quantity AS cycleQuantity,q.color,q.coupon_code AS couponCode,q.base_total AS baseTotal,q.discount_total AS discount,q.final_total AS finalTotal,q.promotion_name AS promotion,q.status,q.created_at AS createdAt FROM quotations q JOIN products p ON p.id=q.product_id WHERE q.archived=FALSE ORDER BY q.id DESC");}
    @GetMapping("/quotations/{id}") public Map<String,Object> quotation(@PathVariable long id){
        List<Map<String,Object>> headers=db.queryForList("SELECT q.id,q.customer_name AS customerName,q.product_id AS productId,p.name AS product,q.cycle_quantity AS cycleQuantity,q.color,q.coupon_code AS couponCode,q.base_total AS baseTotal,q.discount_total AS discount,q.discounted_total AS discountedTotal,q.tax_percent AS taxPercent,q.tax_total AS tax,q.final_total AS finalTotal,q.promotion_name AS promotion,q.status,q.created_at AS createdAt FROM quotations q JOIN products p ON p.id=q.product_id WHERE q.id=? AND q.archived=FALSE",id);
        if(headers.isEmpty())throw new NoSuchElementException("Quotation not found");
        Map<String,Object> result=new LinkedHashMap<>(headers.get(0));
        result.put("items",db.queryForList("SELECT component_id AS componentId,component_name_snapshot AS component,quantity,unit_price AS unitPrice,base_total AS baseTotal,discount_amount AS discount,final_total AS finalTotal FROM quotation_items WHERE quotation_id=? ORDER BY id",id));return result;
    }
    @PostMapping("/quotations/{id}/confirm") public void confirm(@PathVariable long id){operations.confirmQuotation(id);}
    @PostMapping("/quotations/{id}/cancel") public void cancel(@PathVariable long id){operations.cancelQuotation(id);}
    @DeleteMapping("/quotations/{id}") public void delete(@PathVariable long id){operations.deleteDraft(id);}
    private String str(Map<String,Object> x,String key){return x.get(key)==null?"":String.valueOf(x.get(key)).trim();}
    private Number num(Map<String,Object> x,String key){try{return new BigDecimal(str(x,key));}catch(Exception ex){throw new IllegalArgumentException("Invalid number for "+key);}}
    private BigDecimal decimal(Map<String,Object> x,String key){return num(x,key) instanceof BigDecimal b?b:new BigDecimal(num(x,key).toString());}
    private boolean bool(Map<String,Object> x,String key){return Boolean.parseBoolean(str(x,key));}
}
