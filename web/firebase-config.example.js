// Copia este archivo como firebase-config.js (en esta misma carpeta web/) y completa los datos.
// firebase-config.js esta en .gitignore, igual que config.h del ESP32 y google-services.json.
//
// De donde sale cada dato (es el MISMO proyecto de Firebase que usan la app Android y el ESP32):
//  - apiKey:      el mismo FIREBASE_API_KEY de esp32_nutripaws/config.h
//                 (o "current_key" en app/google-services.json).
//  - databaseURL: el mismo FIREBASE_DB_URL de config.h (termina en firebaseio.com).
//  - projectId:   lo que va antes de "-default-rtdb" en databaseURL.
//  - authDomain:  projectId + ".firebaseapp.com".
// Opcional: si registras una "app web" en la consola (Configuracion del proyecto → Tus apps → </>),
// Firebase te muestra este mismo objeto ya armado (con appId) y puedes pegarlo tal cual.
export default {
  apiKey: "PEGA_AQUI_LA_API_KEY",
  authDomain: "TU-PROYECTO.firebaseapp.com",
  databaseURL: "https://TU-PROYECTO-default-rtdb.firebaseio.com",
  projectId: "TU-PROYECTO",
};
