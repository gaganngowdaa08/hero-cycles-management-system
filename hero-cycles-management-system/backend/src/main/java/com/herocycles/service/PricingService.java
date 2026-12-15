package com.herocycles.service;

import com.herocycles.dto.QuotationRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.*;

@Service
public class PricingService {
    private final JdbcTemplate db;
    @Value("${app.tax-percent:18}") private BigDecimal taxPercent;
    public PricingService(JdbcTemplate db){this.db=db;}
    private static BigDecimal money(BigDecimal number){return number.setScale(2,RoundingMode.HALF_UP);}

    @Transactional(readOnly=true)
    public Map<String,Object> preview(QuotationRequest request){return calculate(request,null,false);}
    @Transactional
    public Map<String,Object> createQuotation(QuotationRequest request){return calculate(request,null,true);}
    @Transactional
    public Map<String,Object> updateQuotation(long id,QuotationRequest request){return calculate(request,id,true);}

    private Map<String,Object> calculate(QuotationRequest request,Long editId,boolean save){
        int cycles=request.cycleQuantity()==null?1:request.cycleQuantity();
        if(cycles<1||cycles>100) throw new IllegalArgumentException("Cycle quantity must be 1–100");
        LocalDate today=LocalDate.now();
        List<Map<String,Object>> products=db.queryForList("SELECT name,category FROM products WHERE id=? AND active=TRUE",request.productId());
        if(products.isEmpty())throw new IllegalArgumentException("Cycle model not found or inactive");
        String productName=(String)products.get(0).get("name");
        String category=(String)products.get(0).get("category");
        String color=request.color()==null?"":request.color().trim();
        if(!color.isBlank()){
            Integer valid=db.queryForObject("SELECT COUNT(*) FROM product_colors WHERE product_id=? AND color_name=?",Integer.class,request.productId(),color);
            if(valid==null||valid==0)throw new IllegalArgumentException("Invalid colour for this cycle model");
        }
        if(editId!=null){
            List<Map<String,Object>> existing=db.queryForList("SELECT status FROM quotations WHERE id=? FOR UPDATE",editId);
            if(existing.isEmpty())throw new NoSuchElementException("Quotation not found");
            if(!"GENERATED".equals(existing.get(0).get("status")))throw new IllegalStateException("Only draft quotations can be edited");
        }
        BigDecimal baseTotal=BigDecimal.ZERO;
        List<Map<String,Object>> lines=new ArrayList<>();
        Set<Long> seen=new HashSet<>();
        for(QuotationRequest.Item item:request.items()){
            if(!seen.add(item.componentId()))throw new IllegalArgumentException("Component selected twice");
            if(item.quantity()<1||item.quantity()>100)throw new IllegalArgumentException("Invalid component quantity");
            List<Map<String,Object>> component=db.queryForList("SELECT c.name,pc.required,pc.default_quantity FROM product_components pc JOIN components c ON c.id=pc.component_id WHERE pc.product_id=? AND pc.component_id=? AND c.active=TRUE",request.productId(),item.componentId());
            if(component.isEmpty())throw new IllegalArgumentException("Component is not compatible with selected model");
            String name=(String)component.get(0).get("name");
            List<BigDecimal> prices=db.query("SELECT price FROM price_history WHERE component_id=? AND valid_from<=? AND (valid_to IS NULL OR valid_to>=?)",(rs,n)->rs.getBigDecimal(1),item.componentId(),Date.valueOf(today),Date.valueOf(today));
            if(prices.size()!=1)throw new IllegalStateException("Expected one effective price for "+name+", found "+prices.size());
            int requiredQty=item.quantity()*cycles;
            Integer available=db.queryForObject("SELECT COALESCE(SUM(quantity),0) FROM inventory WHERE component_id=?",Integer.class,item.componentId());
            if(available==null||available<requiredQty)throw new IllegalArgumentException("Insufficient stock for "+name+": need "+requiredQty+", available "+available);
            BigDecimal lineBase=money(prices.get(0).multiply(BigDecimal.valueOf(requiredQty)));
            Map<String,Object> line=new LinkedHashMap<>();
            line.put("componentId",item.componentId());line.put("component",name);line.put("quantity",item.quantity());
            line.put("requiredStock",requiredQty);line.put("unitPrice",prices.get(0));line.put("baseTotal",lineBase);
            lines.add(line);baseTotal=baseTotal.add(lineBase);
        }
        List<Map<String,Object>> required=db.queryForList("SELECT pc.component_id AS componentId,pc.default_quantity AS defaultQuantity,c.name FROM product_components pc JOIN components c ON c.id=pc.component_id WHERE pc.product_id=? AND pc.required=TRUE AND c.active=TRUE",request.productId());
        Map<Long,Integer> chosen=new HashMap<>();for(QuotationRequest.Item i:request.items())chosen.put(i.componentId(),i.quantity());
        for(Map<String,Object> r:required){
            long id=((Number)r.get("componentId")).longValue();int minimum=((Number)r.get("defaultQuantity")).intValue();
            if(chosen.getOrDefault(id,0)<minimum)throw new IllegalArgumentException(r.get("name")+" requires at least "+minimum+" per cycle");
        }
        String coupon=request.couponCode()==null?"":request.couponCode().trim().toUpperCase(Locale.ROOT);
        BigDecimal discount=BigDecimal.ZERO;String promotionName="No coupon";
        if(!coupon.isEmpty()){
            List<Map<String,Object>> candidates=db.queryForList("SELECT name,discount_type,discount_value,min_order_value,max_discount,applicable_category,start_date,end_date,active FROM promotions WHERE UPPER(code)=?",coupon);
            if(candidates.isEmpty())throw new IllegalArgumentException("Coupon code not found");
            Map<String,Object> promo=candidates.get(0);
            LocalDate start=((Date)promo.get("start_date")).toLocalDate();LocalDate end=((Date)promo.get("end_date")).toLocalDate();
            if(!Boolean.TRUE.equals(promo.get("active"))||today.isBefore(start)||today.isAfter(end))throw new IllegalArgumentException("Coupon is inactive or outside its valid dates");
            if(promo.get("applicable_category")!=null&&!category.equals(promo.get("applicable_category")))throw new IllegalArgumentException("Coupon is not valid for "+category+" cycles");
            if(baseTotal.compareTo((BigDecimal)promo.get("min_order_value"))<0)throw new IllegalArgumentException("Coupon minimum order value not reached");
            BigDecimal value=(BigDecimal)promo.get("discount_value");
            discount="PERCENTAGE".equals(promo.get("discount_type"))?money(baseTotal.multiply(value).divide(BigDecimal.valueOf(100),2,RoundingMode.HALF_UP)):value;
            if(promo.get("max_discount")!=null)discount=discount.min((BigDecimal)promo.get("max_discount"));
            discount=discount.min(baseTotal);promotionName=(String)promo.get("name");
        }
        BigDecimal subtotal=money(baseTotal.subtract(discount));
        BigDecimal tax=money(subtotal.multiply(taxPercent).divide(BigDecimal.valueOf(100),2,RoundingMode.HALF_UP));
        BigDecimal finalAmount=money(subtotal.add(tax));
        BigDecimal allocated=BigDecimal.ZERO;
        for(int i=0;i<lines.size();i++){
            Map<String,Object> line=lines.get(i);
            BigDecimal lineBase=(BigDecimal)line.get("baseTotal");
            BigDecimal share=(i==lines.size()-1)?discount.subtract(allocated):
                (baseTotal.signum()==0?BigDecimal.ZERO:money(discount.multiply(lineBase).divide(baseTotal,2,RoundingMode.HALF_UP)));
            allocated=allocated.add(share);line.put("discount",share);line.put("finalTotal",lineBase.subtract(share));
        }
        Long quoteId=editId;
        if(save){
            if(editId!=null){
                db.update("UPDATE quotations SET customer_name=?,product_id=?,base_total=?,discount_total=?,discounted_total=?,tax_percent=?,tax_total=?,final_total=?,promotion_name=?,cycle_quantity=?,color=?,coupon_code=? WHERE id=?",request.customerName().trim(),request.productId(),baseTotal,discount,subtotal,taxPercent,tax,finalAmount,promotionName,cycles,color,coupon,editId);
                db.update("DELETE FROM quotation_items WHERE quotation_id=?",editId);
            }else{
                final BigDecimal b=baseTotal,d=discount,s=subtotal,t=tax,f=finalAmount;
                final String promo=promotionName;
                KeyHolder keys=new GeneratedKeyHolder();
                db.update(connection->{PreparedStatement ps=connection.prepareStatement("INSERT INTO quotations(customer_name,product_id,base_total,discount_total,discounted_total,tax_percent,tax_total,final_total,promotion_name,cycle_quantity,color,coupon_code) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",Statement.RETURN_GENERATED_KEYS);
                    ps.setString(1,request.customerName().trim());ps.setLong(2,request.productId());ps.setBigDecimal(3,b);ps.setBigDecimal(4,d);ps.setBigDecimal(5,s);ps.setBigDecimal(6,taxPercent);ps.setBigDecimal(7,t);ps.setBigDecimal(8,f);ps.setString(9,promo);ps.setInt(10,cycles);ps.setString(11,color);ps.setString(12,coupon);return ps;},keys);
                quoteId=Objects.requireNonNull(keys.getKey()).longValue();
            }
            for(Map<String,Object> line:lines)db.update("INSERT INTO quotation_items(quotation_id,component_id,component_name_snapshot,quantity,unit_price,base_total,discount_amount,final_total) VALUES(?,?,?,?,?,?,?,?)",quoteId,line.get("componentId"),line.get("component"),line.get("quantity"),line.get("unitPrice"),line.get("baseTotal"),line.get("discount"),line.get("finalTotal"));
        }
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("quotationId",quoteId);result.put("customerName",request.customerName().trim());result.put("product",productName);result.put("productId",request.productId());result.put("category",category);result.put("cycleQuantity",cycles);result.put("color",color);result.put("couponCode",coupon);result.put("createdDate",today);result.put("items",lines);result.put("baseTotal",baseTotal);result.put("promotion",promotionName);result.put("discount",discount);result.put("discountedTotal",subtotal);result.put("taxPercent",taxPercent);result.put("tax",tax);result.put("finalTotal",finalAmount);result.put("status",save?"GENERATED":"PREVIEW");
        return result;
    }
}
