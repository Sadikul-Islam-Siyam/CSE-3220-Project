function attachScanner(form, input) {
  if (!globalThis.BarcodeDetector || !navigator.mediaDevices?.getUserMedia) return;
  const button = document.createElement("button");
  button.type = "button";
  button.textContent = "Scan with camera";
  const preview = document.createElement("video");
  preview.muted = true;
  preview.playsInline = true;
  preview.hidden = true;
  preview.style.width = "100%";
  const message = document.createElement("span");
  message.setAttribute("role", "status");
  form.append(button, preview, message);
  let stream;
  let generation = 0;
  const stop = () => {
    generation++;
    stream?.getTracks().forEach(track => track.stop());
    stream = undefined;
    preview.srcObject = null;
    preview.hidden = true;
    button.textContent = "Scan with camera";
  };
  form.closest("details")?.addEventListener("toggle", event => {
    if (!event.currentTarget.open) stop();
  });
  button.addEventListener("click", async () => {
    if (stream) {
      stop();
      return;
    }
    const started = ++generation;
    button.disabled = true;
    message.textContent = "";
    try {
      const detector = new BarcodeDetector({formats:["qr_code"]});
      const camera = await navigator.mediaDevices.getUserMedia({video:{facingMode:{ideal:"environment"}}, audio:false});
      if (started !== generation || !button.isConnected) {
        camera.getTracks().forEach(track => track.stop());
        return;
      }
      stream = camera;
      preview.srcObject = stream;
      preview.hidden = false;
      await preview.play();
      button.textContent = "Stop camera";
      button.disabled = false;
      const detect = async () => {
        if (started !== generation) return;
        if (!button.isConnected) {
          stop();
          return;
        }
        try {
          const values = await detector.detect(preview);
          if (started !== generation) return;
          const match = values.find(value => /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(value.rawValue));
          if (match) {
            input.value = match.rawValue;
            message.textContent = "Container QR scanned.";
            stop();
          } else {
            window.setTimeout(detect, 180);
          }
        } catch {
          stop();
          message.textContent = "Camera scan failed. Enter the QR ID manually.";
        }
      };
      window.setTimeout(detect, 180);
    } catch {
      if (started === generation) {
        stop();
        message.textContent = "Camera unavailable. Enter the QR ID manually.";
      }
    } finally {
      button.disabled = false;
    }
  });
}

const qr = {name:"qr", label:"Container QR ID", attach:attachScanner};
const number = (name,label,step="1") => ({name,label,type:"number",step});
const id = number("id","Record ID");
const catalog = [
  {name:"name",label:"Packaging type"}, number("deposit","Deposit","0.01"),
  number("dailyFee","Daily late fee","0.01"), number("maxDays","Borrow days")
];
const location = [number("typeId","Container type ID"),number("partnerId","Partner ID")];

export const actions = [
  {label:"View container types", roles:["GUEST","ADMIN","SELLER","BUYER"], path:"/container-types"},
  {label:"Add container type", roles:["ADMIN"], path:"/container-types", method:"POST", fields:catalog},
  {label:"Edit container type", roles:["ADMIN"], path:v=>"/container-types/"+v.id, method:"PUT",
    fields:[id,...catalog], body:({id,...data})=>data},
  {label:"Delete container type", roles:["ADMIN"], path:v=>"/container-types/"+v.id, method:"DELETE", fields:[id]},
  {label:"List containers", roles:["ADMIN","SELLER"], path:"/containers"},
  {label:"Register container", roles:["ADMIN"], path:"/containers", method:"POST", fields:location},
  {label:"Move or reclassify container", roles:["ADMIN"], path:v=>"/containers/"+v.id, method:"PUT",
    fields:[id,...location], body:({id,...data})=>data},
  {label:"Retire container", roles:["ADMIN"], path:v=>"/containers/"+v.id, method:"DELETE", fields:[id]},
  {label:"Show container QR label", roles:["ADMIN","SELLER"], path:v=>"/containers/"+v.id+"/qr.png", fields:[id]},
  {label:"Look up a container by QR", roles:["ADMIN","SELLER"], path:v=>"/containers/qr/"+encodeURIComponent(v.qr), fields:[qr]},
  {label:"Issue container", roles:["SELLER"], path:"/borrows/issue", method:"POST", fields:[qr,number("buyerId","Buyer account ID")]},
  {label:"Receive return", roles:["SELLER"], path:"/borrows/return", method:"POST", fields:[qr]},
  {label:"Inspect return", roles:["SELLER"], path:"/inspections", method:"POST", fields:[
    number("borrowId","Borrow ID"), {name:"condition", label:"Condition", options:["PASS","DAMAGED","SCRAP"]},
    {name:"notes", label:"Notes", required:false}
  ]},
  {label:"Report container lost", roles:["SELLER"], path:"/borrows/lost", method:"POST", fields:[qr]},
  {label:"Complete cleaning", roles:["SELLER"], path:"/borrows/sanitize", method:"POST", fields:[qr]},
  {label:"Complete repair", roles:["SELLER"], path:"/borrows/repair", method:"POST", fields:[qr]},
  {label:"View borrow history", roles:["ADMIN","SELLER","BUYER"], path:"/borrows/history"}
];
