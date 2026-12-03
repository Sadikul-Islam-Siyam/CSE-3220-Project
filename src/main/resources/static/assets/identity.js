const email = {name:"email", label:"Email", type:"email", autocomplete:"email"};
const password = {name:"password", label:"Password", type:"password", autocomplete:"new-password"};
const sellerId = {name:"sellerId", label:"Seller account ID", type:"number"};
const partnerId = {name:"id", label:"Partner ID", type:"number"};
const name = {name:"name", label:"Location name"};
const address = {name:"address", label:"Street address"};

export const actions = [
  {label:"Sign in", roles:["GUEST"], login:true, fields:[email, {...password, autocomplete:"current-password"}]},
  {label:"Register as a buyer", roles:["GUEST"], path:"/auth/register", method:"POST", fields:[email,password]},
  {label:"Create seller account", roles:["ADMIN"], path:"/auth/sellers", method:"POST", fields:[email,password]},
  {label:"List partner locations", roles:["ADMIN"], path:"/partners"},
  {label:"Add partner location", roles:["ADMIN"], path:"/partners", method:"POST", fields:[sellerId,name,address]},
  {label:"Edit partner location", roles:["ADMIN"], path:v=>"/partners/"+v.id, method:"PUT",
    fields:[partnerId,name,address], body:({name,address})=>({name,address})},
  {label:"Deactivate partner location", roles:["ADMIN"], path:v=>"/partners/"+v.id, method:"DELETE", fields:[partnerId]}
];
