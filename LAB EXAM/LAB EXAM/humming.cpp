#include <iostream>
using namespace std;

void h4()
{
    int dp[8];
    int a, b, c, d;

    cout << "SENDER SIDE\n";
    cout << "Enter 4 data bits: ";
    cin >> d >> c >> b >> a;

    dp[7] = d;
    dp[6] = c;
    dp[5] = b;
    dp[3] = a;

    dp[1] = dp[3] ^ dp[5] ^ dp[7];
    dp[2] = dp[3] ^ dp[6] ^ dp[7];
    dp[4] = dp[5] ^ dp[6] ^ dp[7];

    cout << "Data sent (7 bits): ";
    for (int i = 7; i >= 1; i--)
        cout << dp[i] << " ";
    cout << "\n\n";

    int rec[8];
    cout << "--- RECEIVER SIDE ---\n";
    cout << "Enter 7 received bits: ";
    for (int i = 7; i >= 1; i--)
    {
        cin >> rec[i];
    }

    int x = rec[1] ^ rec[3] ^ rec[5] ^ rec[7];
    int y = rec[2] ^ rec[3] ^ rec[6] ^ rec[7];
    int z = rec[4] ^ rec[5] ^ rec[6] ^ rec[7];

    int res = (z * 4) + (y * 2) + (x * 1);

    if (res != 0)
    {
        cout << "Error detected at position: " << res << "\n";
        rec[res] ^= 1;
        cout << "Corrected data: ";
        for (int i = 7; i >= 1; i--)
            cout << rec[i];
        cout << "\n";
    }
    else
    {
        cout << "No error detected\n";
        cout << "Correct data: ";
        for (int i = 7; i >= 1; i--)
            cout << rec[i];
        cout << "\n";
    }
}

void h7()
{
    int dp[12];
    int a, b, c, d, e, f, g;

    cout << "SENDER SIDE\n";
    cout << "Enter 7 data bits: ";
    cin >> g >> f >> e >> d >> c >> b >> a;

    dp[11] = g;
    dp[10] = f;
    dp[9] = e;
    dp[7] = d;
    dp[6] = c;
    dp[5] = b;
    dp[3] = a;

    dp[1] = dp[3] ^ dp[5] ^ dp[7] ^ dp[9] ^ dp[11];
    dp[2] = dp[3] ^ dp[6] ^ dp[7] ^ dp[10] ^ dp[11];
    dp[4] = dp[5] ^ dp[6] ^ dp[7];
    dp[8] = dp[9] ^ dp[10] ^ dp[11];

    cout << "Data sent (11 bits): ";
    for (int i = 11; i >= 1; i--)
        cout << dp[i] << " ";
    cout << "\n\n";

    int rec[12];
    cout << "--- RECEIVER SIDE ---\n";
    cout << "Enter 11 received bits: ";
    for (int i = 11; i >= 1; i--)
    {
        cin >> rec[i];
    }

    int w = rec[1] ^ rec[3] ^ rec[5] ^ rec[7] ^ rec[9] ^ rec[11];
    int x = rec[2] ^ rec[3] ^ rec[6] ^ rec[7] ^ rec[10] ^ rec[11];
    int y = rec[4] ^ rec[5] ^ rec[6] ^ rec[7];
    int z = rec[8] ^ rec[9] ^ rec[10] ^ rec[11];

    int res = (z * 8) + (y * 4) + (x * 2) + (w * 1);

    if (res != 0)
    {
        cout << "Error detected at position: " << res << "\n";
        rec[res] ^= 1;
        cout << "Corrected data: ";
        for (int i = 11; i >= 1; i--)
            cout << rec[i];
        cout << "\n";
    }
    else
    {
        cout << "No error detected\n";
        cout << "Correct data: ";
        for (int i = 11; i >= 1; i--)
            cout << rec[i];
        cout << "\n";
    }
}

int main()
{
    int ch;
    cout << "1. 4-bit Data\n";
    cout << "2. 7-bit Data\n";
    cout << "Enter choice: ";
    cin >> ch;

    if (ch == 1)
    {
        h4();
    }
    else if (ch == 2)
    {
        h7();
    }
    else
    {
        cout << "Invalid choice\n";
    }

    return 0;
}


