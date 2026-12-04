export const actions = [
  {label:"View wallet balance", roles:["BUYER"], path:"/wallets/balance"},
  {label:"Simulate wallet top-up", roles:["BUYER"], path:"/wallets/top-up", method:"POST",
    fields:[{name:"amount",label:"Amount",type:"number",step:"0.01"}]},
  {label:"View wallet activity", roles:["BUYER"], path:"/wallets/transactions"},
  {label:"Audit buyer wallet", roles:["ADMIN"], path:v=>"/wallets/transactions/"+v.id,
    fields:[{name:"id",label:"Buyer account ID",type:"number"}]}
];
