# A1 Ajab Bazaar — Desktop Admin Console

This standalone browser admin console lets authorized Owners & Admins manage **A1 Ajab Bazaar** from any Windows, Mac, Linux, or Chromebook computer. It connects directly to **`a1-ajab-bazaar-gift-fbfd1`** (`(default)` Firestore database) and enforces the exact same `users/{uid}` role check (`role = "owner"` or `"admin"`) and `firestore.rules`.

## Deploy to Firebase Hosting (Free HTTPS URL)
1. Install Firebase CLI (once): `npm install -g firebase-tools`
2. Log in: `firebase login`
3. Deploy rules + desktop admin panel:
   ```bash
   firebase deploy --only hosting,firestore:rules --project a1-ajab-bazaar-gift-fbfd1
   ```
4. Open `https://a1-ajab-bazaar-gift-fbfd1.web.app` on any desktop browser and sign in with your authorized Owner/Admin email & password.

## Features Included
- **Dashboard:** Verified paid revenue, pending UTR count, live vs pending products, sellers, customers, and recent orders.
- **Orders:** Search, status filter, update order status, courier/AWB tracking numbers, and Verify Paid.
- **Products:** Search, filter (`Pending Review`, `Live Only`, `Out of Stock`), edit price/stock, hide/enable, approve/reject seller submissions.
- **Sellers:** Approve, suspend, and toggle video upload permission.
- **Customers & Support Chats:** Live searchable directories synced with the Android app.
- **Store Settings:** Live edit store name, tagline, WhatsApp, UPI ID, delivery charges, and seasonal header occasion.
