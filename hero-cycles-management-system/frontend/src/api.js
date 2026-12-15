import axios from "axios";
const api=axios.create({baseURL:import.meta.env.VITE_API_URL||"http://localhost:8095/api",timeout:20000});
export const endpoints={
  all:()=>Promise.all([api.get('/products'),api.get('/components'),api.get('/inventory'),api.get('/promotions'),api.get('/quotations'),api.get('/inventory/movements'),api.get('/prices')]),
  modelParts:id=>api.get(`/products/${id}/components`),colors:id=>api.get(`/products/${id}/colors`),
  preview:x=>api.post('/pricing/preview',x),save:x=>api.post('/pricing/calculate',x),updateQuote:(id,x)=>api.put(`/quotations/${id}`,x),getQuote:id=>api.get(`/quotations/${id}`),
  confirm:id=>api.post(`/quotations/${id}/confirm`),cancel:id=>api.post(`/quotations/${id}/cancel`),deleteQuote:id=>api.delete(`/quotations/${id}`),
  adjust:x=>api.post('/inventory/adjust',x),reorder:(id,x)=>api.put(`/inventory/${id}/reorder`,x),newPrice:x=>api.post('/prices',x),
  createPromo:x=>api.post('/promotions',x),updatePromo:(id,x)=>api.put(`/promotions/${id}`,x),disablePromo:id=>api.delete(`/promotions/${id}`),
  createModel:x=>api.post('/products',x),updateModel:(id,x)=>api.put(`/products/${id}`,x),removeModel:id=>api.delete(`/products/${id}`),
  createPart:x=>api.post('/components',x),updatePart:(id,x)=>api.put(`/components/${id}`,x),removePart:id=>api.delete(`/components/${id}`),
  saveBill:(id,x)=>api.put(`/products/${id}/components`,x),addColor:(id,x)=>api.post(`/products/${id}/colors`,x),removeColor:id=>api.delete(`/colors/${id}`),updateColor:(id,x)=>api.put(`/colors/${id}`,x)
};
export default api;
