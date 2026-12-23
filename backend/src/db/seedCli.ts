import { loadConfig } from '../config/env.js';
import { openDatabase } from './connection.js';
import { seedDatabase } from './seed.js';

const config = loadConfig();
const db = openDatabase(config.databasePath);
const result = seedDatabase(db);
console.log('Seed completed:', result);
db.close();
