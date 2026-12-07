# Batch E setup (calls + live)

## 1. TURN (pehle ye karo)
Metered ke purane credentials index.html me public the -> Metered dashboard me rotate karo (naya key/credential).
Firestore me doc banao: config/calls
  { meteredHost: "yourapp.metered.live", meteredKey: "NEW_API_KEY" }
  (ya manual: ice: [ {urls:["turn:..."], username:"..", credential:".."} ])
Web ke index.html me ICE_SERVERS ko `let` banao aur ye fxSync() ke shuru me daalo:
  fs.collection('config').doc('calls').get().then(async d=>{const c=d.data()||{};let l=[];if(c.meteredHost&&c.meteredKey){try{l=await (await fetch('https://'+c.meteredHost+'/api/v1/turn/credentials?apiKey='+c.meteredKey)).json()}catch(e){}}if(!l.length)l=c.ice||[];if(l.length)ICE_SERVERS=[{urls:['stun:stun.l.google.com:19302']},...l]}).catch(()=>{});
Note: signed-in user ye key padh sakta hai (client-side ki limit). Rotate karna ab sirf Firestore me hota hai.

## 2. Firestore rules (add karo)
match /config/calls { allow read: if request.auth != null; allow write: if request.auth.token.email == 'kuttabhai1222@gmail.com'; }
match /fcm/{uid} { allow read, write: if request.auth != null && request.auth.uid == uid; }
(calls, lives, sig, chat wali rules web me pehle se hain.)

## 3. FCM push (optional, Blaze plan)
functions/ folder me: npm i, firebase deploy --only functions
Bina isse bhi incoming call chalta hai: Settings > "Ring even when app is closed" ON.

## 4. Phone me
Settings > Calls & Live: full-screen popup allow, battery unrestricted, Test TURN.
