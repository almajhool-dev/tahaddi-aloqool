import { initializeApp } from 'firebase/app';
import { getAuth, GoogleAuthProvider } from 'firebase/auth';
import { getFirestore } from 'firebase/firestore';

export const ADMIN_EMAIL = 'pendragonartoriasama@gmail.com';

const firebaseConfig = {
  apiKey: 'AIzaSyDx7H-70NR70kKEvAvFCrTObdTpUTG2Cxs',
  authDomain: 'tahaddi-aloqool-app.firebaseapp.com',
  projectId: 'tahaddi-aloqool-app',
  storageBucket: 'tahaddi-aloqool-app.firebasestorage.app',
  messagingSenderId: '464686274968',
  appId: '1:464686274968:web:498e7b081abb4130a373ed'
};

export const app = initializeApp(firebaseConfig);
export const auth = getAuth(app);
export const googleProvider = new GoogleAuthProvider();
export const db = getFirestore(app);
