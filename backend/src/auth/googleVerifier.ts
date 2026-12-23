import { OAuth2Client } from 'google-auth-library';
import admin from 'firebase-admin';
import fs from 'node:fs';
import type { AppConfig } from '../config/env.js';

export interface VerifiedGoogleIdentity {
  sub: string;
  email: string;
  emailVerified: boolean;
  name: string;
  picture?: string;
}

export interface GoogleTokenVerifier {
  verifyIdToken(idToken: string): Promise<VerifiedGoogleIdentity>;
}

let firebaseInitialized = false;

export function ensureFirebaseAdmin(config: AppConfig): admin.app.App | null {
  if (firebaseInitialized && admin.apps.length > 0) {
    return admin.apps[0]!;
  }
  try {
    let serviceAccount: admin.ServiceAccount | null = null;
    if (config.firebaseServiceAccountJson) {
      serviceAccount = JSON.parse(config.firebaseServiceAccountJson) as admin.ServiceAccount;
    } else if (config.firebaseServiceAccountPath && fs.existsSync(config.firebaseServiceAccountPath)) {
      serviceAccount = JSON.parse(fs.readFileSync(config.firebaseServiceAccountPath, 'utf8')) as admin.ServiceAccount;
    }
    if (!serviceAccount) return null;
    const app = admin.apps.length > 0 ? admin.apps[0]! : admin.initializeApp({
      credential: admin.credential.cert(serviceAccount)
    });
    firebaseInitialized = true;
    return app;
  } catch (err) {
    console.error('[FirebaseAdmin] Initialization failed:', (err as Error).message);
    return null;
  }
}

export function createGoogleVerifier(config: AppConfig): GoogleTokenVerifier {
  const oauthClient = new OAuth2Client();
  const firebaseApp = ensureFirebaseAdmin(config);

  return {
    async verifyIdToken(idToken: string): Promise<VerifiedGoogleIdentity> {
      if (!idToken || typeof idToken !== 'string' || idToken.length < 20) {
        throw new Error('Missing or malformed Google ID token');
      }

      // 1. Try Firebase Auth ID token first if Firebase Admin SDK is configured
      if (firebaseApp) {
        try {
          const decoded = await firebaseApp.auth().verifyIdToken(idToken, true);
          if (decoded.email) {
            return {
              sub: decoded.uid,
              email: decoded.email.toLowerCase(),
              emailVerified: Boolean(decoded.email_verified),
              name: decoded.name || decoded.email.split('@')[0],
              picture: decoded.picture
            };
          }
        } catch {
          // Fall through to standard Google OAuth2 ID Token verification
        }
      }

      // 2. Verify standard Google Sign-In OAuth2 ID Token against Google's public certs
      const verifyOptions: { idToken: string; audience?: string[] } = { idToken };
      if (config.googleClientIds.length > 0) {
        verifyOptions.audience = config.googleClientIds;
      }

      const ticket = await oauthClient.verifyIdToken(verifyOptions);
      const payload = ticket.getPayload();
      if (!payload || !payload.sub || !payload.email) {
        throw new Error('Google token payload is missing required identity fields');
      }
      if (!payload.email_verified) {
        throw new Error('Google email address must be verified');
      }

      return {
        sub: payload.sub,
        email: payload.email.toLowerCase(),
        emailVerified: true,
        name: payload.name || payload.email.split('@')[0],
        picture: payload.picture
      };
    }
  };
}
